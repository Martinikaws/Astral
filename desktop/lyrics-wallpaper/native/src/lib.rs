//! Puts a window between the Windows wallpaper and the desktop icons.
//!
//! Windows has no public call for this. Explorer keeps the icons in a window called
//! `SHELLDLL_DefView`, and an undocumented message makes it split the wallpaper into a layer of its
//! own, so another window fits in between. Where that layer sits differs per Windows version; see
//! [`layout`]. The decisions are kept free of Windows calls so they can be tested anywhere.

pub mod layout;

#[cfg(windows)]
mod windows;
#[cfg(windows)]
pub use windows::{is_covered, monitors, Underlay};

/// Screen area in physical pixels.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Rect {
    pub left: i32,
    pub top: i32,
    pub right: i32,
    pub bottom: i32,
}

impl Rect {
    pub fn width(&self) -> i32 {
        self.right - self.left
    }

    pub fn height(&self) -> i32 {
        self.bottom - self.top
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Monitor {
    pub area: Rect,
    /// `area` without the taskbar.
    pub work: Rect,
    pub primary: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Error {
    /// Explorer is not running, or another program replaces the desktop.
    NoDesktop,
    /// Explorer did not make a wallpaper layer. The window was left as it was.
    NoLayer,
    /// The window no longer exists. Explorer takes it along when it restarts: make a new one.
    WindowGone,
    /// Windows refused a step; holds the step and `GetLastError`.
    Refused(&'static str, u32),
}

impl std::fmt::Display for Error {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Error::NoDesktop => write!(f, "the Windows desktop was not found"),
            Error::NoLayer => write!(f, "Explorer made no layer behind the desktop icons"),
            Error::WindowGone => write!(f, "the wallpaper window no longer exists"),
            Error::Refused(step, code) => write!(f, "{step} failed with Windows error {code}"),
        }
    }
}

impl std::error::Error for Error {}
