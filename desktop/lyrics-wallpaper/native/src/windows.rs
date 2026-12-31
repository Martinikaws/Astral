use std::{ptr::null, ptr::null_mut, thread::sleep, time::Duration};

use windows_sys::{
    core::{w, BOOL, PCWSTR},
    Win32::{
        Foundation::{GetLastError, SetLastError, HWND, LPARAM, POINT, RECT},
        Graphics::{
            Dwm::{DwmGetWindowAttribute, DWMWA_CLOAKED},
            Gdi::{
                EnumDisplayMonitors, GetMonitorInfoW, RedrawWindow, ScreenToClient, HDC, HMONITOR,
                MONITORINFO, RDW_ALLCHILDREN, RDW_ERASE, RDW_INVALIDATE,
            },
        },
        System::StationsAndDesktops::{CloseDesktop, OpenInputDesktop, DESKTOP_READOBJECTS},
        UI::WindowsAndMessaging::*,
    },
};

use crate::{
    layout::{covers, is_screen_sized, place, Found, Place},
    Error, Monitor, Rect,
};

/// Asks Explorer to put the wallpaper in a window of its own. Undocumented, used by every live
/// wallpaper program since Windows 8.
const SPLIT_WALLPAPER: u32 = 0x052C;

fn h(handle: isize) -> HWND {
    handle as HWND
}

fn found(handle: HWND) -> Option<isize> {
    (!handle.is_null()).then_some(handle as isize)
}

fn child(parent: HWND, after: HWND, class: PCWSTR) -> HWND {
    unsafe { FindWindowExW(parent, after, class, null()) }
}

fn rect_of(window: HWND) -> Rect {
    let mut r = RECT { left: 0, top: 0, right: 0, bottom: 0 };
    unsafe { GetWindowRect(window, &mut r) };
    rect(r)
}

fn rect(r: RECT) -> Rect {
    Rect { left: r.left, top: r.top, right: r.right, bottom: r.bottom }
}

fn look() -> Option<Found> {
    let progman = unsafe { FindWindowW(w!("Progman"), null()) };
    if progman.is_null() {
        return None;
    }
    let ex_style = unsafe { GetWindowLongPtrW(progman, GWL_EXSTYLE) } as u32;

    let mut worker_in_progman = null_mut();
    loop {
        worker_in_progman = child(progman, worker_in_progman, w!("WorkerW"));
        if worker_in_progman.is_null() || is_screen_sized(rect_of(worker_in_progman)) {
            break;
        }
    }

    unsafe extern "system" fn behind_icons(window: HWND, out: LPARAM) -> BOOL {
        if child(window, null_mut(), w!("SHELLDLL_DefView")).is_null() {
            return 1;
        }
        // The next top-level WorkerW in z-order is the wallpaper's.
        let worker = child(null_mut(), window, w!("WorkerW"));
        if !worker.is_null() && is_screen_sized(rect_of(worker)) {
            *(out as *mut isize) = worker as isize;
        }
        1
    }
    let mut behind: isize = 0;
    unsafe { EnumWindows(Some(behind_icons), &mut behind as *mut isize as LPARAM) };

    Some(Found {
        progman: progman as isize,
        progman_composited: ex_style & WS_EX_NOREDIRECTIONBITMAP != 0,
        icons_in_progman: found(child(progman, null_mut(), w!("SHELLDLL_DefView"))),
        worker_in_progman: found(worker_in_progman),
        worker_behind_icons: (behind != 0).then_some(behind),
    })
}

/// Finds the place, making Explorer create it when it isn't there. Takes up to about a second.
fn prepare() -> Result<Place, Error> {
    let before = look().ok_or(Error::NoDesktop)?;
    if let Some(place) = place(&before) {
        return Ok(place);
    }
    // The second form is only for versions that ignore the first: sent afterwards on new versions,
    // it takes the layer away again.
    for (wparam, lparam) in [(0xD, 1), (0, 0)] {
        unsafe {
            let progman = h(before.progman);
            SendMessageTimeoutW(progman, SPLIT_WALLPAPER, wparam, lparam, SMTO_NORMAL, 500, null_mut());
        }
        for _ in 0..5 {
            if let Some(place) = look().as_ref().and_then(place) {
                return Ok(place);
            }
            sleep(Duration::from_millis(50));
        }
    }
    Err(Error::NoLayer)
}

/// A window that sits behind the desktop icons. Use it from the thread that made the window.
#[derive(Debug)]
pub struct Underlay {
    window: isize,
    area: Rect,
    place: Place,
    style: isize,
    ex_style: isize,
}

impl Underlay {
    /// Moves a top-level window behind the icons, over `area` of the screen.
    pub fn attach(window: isize, area: Rect) -> Result<Self, Error> {
        if unsafe { IsWindow(h(window)) } == 0 {
            return Err(Error::WindowGone);
        }
        let place = prepare()?;
        let (style, ex_style) = unsafe {
            (GetWindowLongPtrW(h(window), GWL_STYLE), GetWindowLongPtrW(h(window), GWL_EXSTYLE))
        };
        let underlay = Underlay { window, area, place, style, ex_style };
        if let Err(error) = underlay.enter() {
            underlay.restore();
            return Err(error);
        }
        Ok(underlay)
    }

    fn enter(&self) -> Result<(), Error> {
        let window = h(self.window);
        unsafe {
            let frame = WS_POPUP | WS_CAPTION | WS_THICKFRAME | WS_SYSMENU | WS_MINIMIZEBOX | WS_MAXIMIZEBOX;
            let style = (self.style as u32 & !frame) | WS_CHILD;
            // Never in Alt+Tab, never focused by a click.
            let mut ex_style = (self.ex_style as u32 & !WS_EX_APPWINDOW) | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE;
            if self.place.layered {
                ex_style |= WS_EX_LAYERED;
            }
            SetWindowLongPtrW(window, GWL_EXSTYLE, ex_style as isize);
            // A layered window stays invisible until its opacity is set, and this must come before SetParent.
            if self.place.layered && SetLayeredWindowAttributes(window, 0, 255, LWA_ALPHA) == 0 {
                return Err(Error::Refused("SetLayeredWindowAttributes", GetLastError()));
            }
            SetWindowLongPtrW(window, GWL_STYLE, style as isize);
            SetLastError(0);
            if SetParent(window, h(self.place.parent)).is_null() && GetLastError() != 0 {
                return Err(Error::Refused("SetParent", GetLastError()));
            }
        }
        self.arrange()
    }

    fn arrange(&self) -> Result<(), Error> {
        let mut corner = POINT { x: self.area.left, y: self.area.top };
        let below = self.place.below.map_or(HWND_TOP, h);
        unsafe {
            // Children are placed relative to their parent, which starts at the leftmost screen.
            ScreenToClient(h(self.place.parent), &mut corner);
            let flags = SWP_NOACTIVATE | SWP_FRAMECHANGED;
            let (w, h) = (self.area.width(), self.area.height());
            if SetWindowPos(self.window as HWND, below, corner.x, corner.y, w, h, flags) == 0 {
                return Err(Error::Refused("SetWindowPos", GetLastError()));
            }
        }
        Ok(())
    }

    fn in_place(&self) -> bool {
        let window = h(self.window);
        unsafe {
            if GetAncestor(window, GA_PARENT) != h(self.place.parent) || rect_of(window) != self.area {
                return false;
            }
            // Below the icons, and nothing the size of a screen in between.
            let Some(icons) = self.place.below else { return true };
            let mut next = GetWindow(h(icons), GW_HWNDNEXT);
            while !next.is_null() && next != window {
                if IsWindowVisible(next) != 0 && is_screen_sized(rect_of(next)) {
                    return false;
                }
                next = GetWindow(next, GW_HWNDNEXT);
            }
            next == window
        }
    }

    /// Call every few seconds. Explorer rebuilds its windows on theme and wallpaper changes, and can
    /// end up in front. Returns whether anything had to be put back.
    ///
    /// On [`Error::WindowGone`] make a new window and attach that; Explorer has restarted.
    pub fn keep(&mut self) -> Result<bool, Error> {
        if unsafe { IsWindow(h(self.window)) } == 0 {
            return Err(Error::WindowGone);
        }
        if self.in_place() {
            return Ok(false);
        }
        let place = prepare()?;
        if place == self.place && unsafe { GetAncestor(h(self.window), GA_PARENT) } == h(place.parent) {
            self.arrange()?;
        } else {
            self.place = place;
            self.enter()?;
        }
        Ok(true)
    }

    /// Whether this is the desktop of Windows 11 24H2 and later. For logs.
    pub fn is_raised(&self) -> bool {
        self.place.layered
    }

    /// Follows a change of resolution or screen.
    pub fn set_area(&mut self, area: Rect) -> Result<(), Error> {
        self.area = area;
        self.arrange()
    }

    /// Makes it a normal window again, hidden.
    pub fn detach(self) {
        self.restore();
    }

    fn restore(&self) {
        let window = h(self.window);
        unsafe {
            if IsWindow(window) == 0 {
                return;
            }
            ShowWindow(window, SW_HIDE);
            SetParent(window, null_mut());
            SetWindowLongPtrW(window, GWL_STYLE, self.style & !(WS_VISIBLE as isize));
            SetWindowLongPtrW(window, GWL_EXSTYLE, self.ex_style);
            let flags = SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED;
            SetWindowPos(window, null_mut(), 0, 0, 0, 0, flags);
            // The classic layer keeps our last picture until it is repainted. Doing this on 24H2
            // paints over the icons.
            if !self.place.layered {
                let flags = RDW_INVALIDATE | RDW_ERASE | RDW_ALLCHILDREN;
                RedrawWindow(h(self.place.parent), null(), null_mut(), flags);
            }
        }
    }
}

pub fn monitors() -> Vec<Monitor> {
    unsafe extern "system" fn add(monitor: HMONITOR, _: HDC, _: *mut RECT, out: LPARAM) -> BOOL {
        let mut info: MONITORINFO = std::mem::zeroed();
        info.cbSize = size_of::<MONITORINFO>() as u32;
        if GetMonitorInfoW(monitor, &mut info) != 0 {
            (*(out as *mut Vec<Monitor>)).push(Monitor {
                area: rect(info.rcMonitor),
                work: rect(info.rcWork),
                primary: info.dwFlags & MONITORINFOF_PRIMARY != 0,
            });
        }
        1
    }
    let mut list: Vec<Monitor> = Vec::new();
    unsafe { EnumDisplayMonitors(null_mut(), null(), Some(add), &mut list as *mut _ as LPARAM) };
    list
}

/// Whether one window hides the whole desktop of a screen (a game, a maximised window), or the
/// session is locked. Ask about once a second and stop drawing while it is true.
pub fn is_covered(monitor: &Monitor) -> bool {
    struct Search {
        work: Rect,
        covered: bool,
    }
    unsafe extern "system" fn check(window: HWND, out: LPARAM) -> BOOL {
        let search = &mut *(out as *mut Search);
        if IsWindowVisible(window) == 0 || IsIconic(window) != 0 {
            return 1;
        }
        // Overlays (screen recorders, game bars) lie over everything and are see-through.
        let ex_style = GetWindowLongPtrW(window, GWL_EXSTYLE) as u32;
        if ex_style & (WS_EX_TRANSPARENT | WS_EX_LAYERED | WS_EX_TOOLWINDOW) != 0 {
            return 1;
        }
        if !covers(rect_of(window), search.work) {
            return 1;
        }
        // Store apps that are suspended, or windows on another virtual desktop, count as visible.
        let mut cloaked = 0u32;
        DwmGetWindowAttribute(window, DWMWA_CLOAKED as u32, &mut cloaked as *mut u32 as *mut _, 4);
        if cloaked != 0 {
            return 1;
        }
        let mut name = [0u16; 32];
        let length = GetClassNameW(window, name.as_mut_ptr(), name.len() as i32).max(0) as usize;
        if matches!(String::from_utf16_lossy(&name[..length]).as_str(), "Progman" | "WorkerW") {
            return 1;
        }
        search.covered = true;
        0
    }
    unsafe {
        let input = OpenInputDesktop(0, 0, DESKTOP_READOBJECTS);
        if input.is_null() {
            return true;
        }
        CloseDesktop(input);
        let mut search = Search { work: monitor.work, covered: false };
        EnumWindows(Some(check), &mut search as *mut Search as LPARAM);
        search.covered
    }
}
