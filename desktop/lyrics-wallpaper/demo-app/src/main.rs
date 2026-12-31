//! Try-out program: the lyrics wallpaper behind the desktop icons, and a small control window.
//! It stands in for the player, plays no sound and touches no files besides WebView2's own cache.
#![cfg_attr(windows, windows_subsystem = "windows")]

#[cfg(not(windows))]
fn main() {
    eprintln!("This demo is for Windows. Open dist/demo.html in a browser instead.");
}

#[cfg(windows)]
fn main() {
    app::run();
}

#[cfg(windows)]
mod app {
    use std::{path::PathBuf, time::{Duration, Instant}};

    use astral_desktop_underlay::{is_covered, monitors, Error, Monitor, Underlay};
    use serde_json::{json, Value};
    use tao::{
        dpi::{LogicalSize, PhysicalPosition, PhysicalSize},
        event::{Event, WindowEvent},
        event_loop::{ControlFlow, EventLoop, EventLoopBuilder, EventLoopProxy, EventLoopWindowTarget},
        platform::windows::{WindowBuilderExtWindows, WindowExtWindows},
        window::{Window, WindowBuilder},
    };
    use wry::{WebContext, WebView, WebViewBuilder, WebViewBuilderExtWindows};

    const PAGE: &str = include_str!("../../dist/demo.html");
    /// wry's own defaults, plus one: the browser must not decide that a window behind the icons is
    /// hidden and stop drawing. We check that ourselves. Both pages share one browser process, so
    /// both must pass the same text.
    const BROWSER_ARGS: &str =
        "--disable-features=msWebOOUI,msPdfOOUI,msSmartScreenProtection,CalculateNativeWinOcclusion";
    const CHECK_EVERY: Duration = Duration::from_secs(1);
    const RETRY_AFTER: Duration = Duration::from_secs(5);

    enum Message {
        FromPanel(String),
        FromWallpaper(String),
    }

    type Fail = Box<dyn std::error::Error>;

    fn page<'a>(
        context: &'a mut WebContext,
        window: &'a Window,
        role: &str,
        events: EventLoopProxy<Message>,
        wrap: fn(String) -> Message,
    ) -> wry::Result<WebView> {
        WebViewBuilder::new_with_web_context(context)
            .with_additional_browser_args(BROWSER_ARGS)
            .with_initialization_script(format!("window.astralRole = '{role}'"))
            .with_ipc_handler(move |request| {
                let _ = events.send_event(wrap(request.into_body()));
            })
            .with_html(PAGE)
            .build(window)
    }

    struct Wallpaper {
        // Order matters: the page goes before its window.
        view: WebView,
        window: Window,
        underlay: Underlay,
        monitor: Monitor,
        show: bool,
        covered: bool,
    }

    impl Wallpaper {
        fn open(
            target: &EventLoopWindowTarget<Message>,
            context: &mut WebContext,
            events: EventLoopProxy<Message>,
        ) -> Result<Self, Fail> {
            let monitor = primary().ok_or("no screen found")?;
            let area = monitor.area;
            let window = WindowBuilder::new()
                .with_title("Astral lyrics wallpaper")
                .with_decorations(false)
                .with_resizable(false)
                .with_visible(false)
                .with_focused(false)
                .with_skip_taskbar(true)
                .with_position(PhysicalPosition::new(area.left, area.top))
                .with_inner_size(PhysicalSize::new(area.width() as u32, area.height() as u32))
                .build(target)?;
            let view = page(context, &window, "wallpaper", events, Message::FromWallpaper)?;
            let underlay = Underlay::attach(window.hwnd(), area)?;
            Ok(Wallpaper { view, window, underlay, monitor, show: false, covered: false })
        }

        fn tell(&self, message: &Value) {
            let _ = self.view.evaluate_script(&format!("window.demo?.receive({message})"));
        }

        /// Keeps words clear of the taskbar.
        fn send_insets(&self) {
            let (area, work, scale) = (self.monitor.area, self.monitor.work, self.window.scale_factor());
            let css = |pixels: i32| pixels as f64 / scale;
            self.tell(&json!({ "type": "settings", "settings": { "insets": {
                "top": css(work.top - area.top), "right": css(area.right - work.right),
                "bottom": css(area.bottom - work.bottom), "left": css(work.left - area.left),
            } } }));
        }

        fn check(&mut self) -> Result<(), Error> {
            if let Some(monitor) = primary().filter(|m| *m != self.monitor) {
                self.monitor = monitor;
                self.underlay.set_area(monitor.area)?;
                self.send_insets();
            }
            self.underlay.keep()?;
            let covered = is_covered(&self.monitor);
            if covered != self.covered {
                self.covered = covered;
                self.tell(&json!({ "type": "visible", "visible": !covered }));
            }
            Ok(())
        }
    }

    fn primary() -> Option<Monitor> {
        let all = monitors();
        all.iter().find(|m| m.primary).or(all.first()).copied()
    }

    fn cache_folder() -> PathBuf {
        std::env::var_os("LOCALAPPDATA")
            .map_or_else(std::env::temp_dir, PathBuf::from)
            .join("AstralLyricsWallpaperDemo")
    }

    pub fn run() {
        let event_loop: EventLoop<Message> = EventLoopBuilder::with_user_event().build();
        let events = event_loop.create_proxy();
        let mut context = WebContext::new(Some(cache_folder()));
        let panel_window = WindowBuilder::new()
            .with_title("Astral lyrics wallpaper demo - close this to stop")
            .with_inner_size(LogicalSize::new(380.0, 480.0))
            .build(&event_loop)
            .expect("the control window could not be made");
        let panel = page(&mut context, &panel_window, "panel", events.clone(), Message::FromPanel)
            .expect("WebView2 could not start");

        let note = |view: &WebView, text: &str| {
            let _ = view.evaluate_script(&format!("window.demo?.note({})", json!(text)));
        };
        let mut wallpaper: Option<Wallpaper> = None;
        let mut status = String::from("Starting");
        let mut next_check = Instant::now();

        event_loop.run(move |event, target, flow| {
            match event {
                Event::NewEvents(_) if Instant::now() >= next_check => {
                    next_check = Instant::now() + CHECK_EVERY;
                    let result = match wallpaper.as_mut() {
                        Some(w) => w.check().map_err(Fail::from),
                        None => Wallpaper::open(target, &mut context, events.clone()).map(|w| {
                            status = format!(
                                "Running behind the icons ({} desktop)",
                                if w.underlay.is_raised() { "Windows 11 24H2 or later" } else { "classic" }
                            );
                            wallpaper = Some(w);
                        }),
                    };
                    if let Err(error) = result {
                        // Explorer restarted or is busy: start over at the next check.
                        status = format!("Trying again: {error}");
                        wallpaper = None;
                        next_check = Instant::now() + RETRY_AFTER;
                    }
                    let covered = wallpaper.as_ref().is_some_and(|w| w.covered);
                    note(&panel, &if covered { "Resting: a window covers the desktop".into() } else { status.clone() });
                }
                Event::UserEvent(Message::FromPanel(text)) => {
                    if let (Some(w), Ok(message)) = (&wallpaper, serde_json::from_str::<Value>(&text)) {
                        if message["type"] != "ready" {
                            w.tell(&message);
                        }
                    }
                }
                Event::UserEvent(Message::FromWallpaper(text)) => {
                    let Ok(message) = serde_json::from_str::<Value>(&text) else { return };
                    let Some(w) = wallpaper.as_mut() else { return };
                    if message["type"] == "ready" {
                        w.send_insets();
                        w.tell(&json!({ "type": "visible", "visible": !w.covered }));
                        let _ = panel.evaluate_script("window.demo?.replay()");
                    } else if message["type"] == "status" {
                        let show = message["show"] == true;
                        if show != w.show {
                            w.show = show;
                            w.window.set_visible(show);
                        }
                    }
                }
                Event::WindowEvent { window_id, event, .. } => match event {
                    WindowEvent::CloseRequested if window_id == panel_window.id() => {
                        if let Some(Wallpaper { view, underlay, window, .. }) = wallpaper.take() {
                            underlay.detach();
                            drop(view);
                            drop(window);
                        }
                        *flow = ControlFlow::Exit;
                        return;
                    }
                    WindowEvent::Destroyed if wallpaper.as_ref().is_some_and(|w| w.window.id() == window_id) => {
                        wallpaper = None;
                    }
                    _ => {}
                },
                _ => {}
            }
            *flow = ControlFlow::WaitUntil(next_check);
        });
    }
}
