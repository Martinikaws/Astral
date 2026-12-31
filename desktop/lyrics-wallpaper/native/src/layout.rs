//! Which window to sit in, and below which one.

use crate::Rect;

/// What was found on the desktop. Handles are plain numbers.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Found {
    pub progman: isize,
    /// `Progman` is drawn by the compositor alone (`WS_EX_NOREDIRECTIONBITMAP`).
    pub progman_composited: bool,
    /// The icon view, when it is a child of `Progman`.
    pub icons_in_progman: Option<isize>,
    /// A screen-sized `WorkerW` inside `Progman`.
    pub worker_in_progman: Option<isize>,
    /// The top-level `WorkerW` right behind the one that holds the icons.
    pub worker_behind_icons: Option<isize>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Place {
    pub parent: isize,
    /// Sit right below this sibling. `None`: the parent holds nothing else.
    pub below: Option<isize>,
    /// The window needs `WS_EX_LAYERED`, or the compositor never shows it.
    pub layered: bool,
}

pub fn place(found: &Found) -> Option<Place> {
    // Windows 11 24H2 and later: icons, wallpaper and our window are all children of Progman. This
    // goes first, because a leftover top-level WorkerW can exist here too, and is never shown.
    if let (true, Some(icons), Some(_)) =
        (found.progman_composited, found.icons_in_progman, found.worker_in_progman)
    {
        return Some(Place { parent: found.progman, below: Some(icons), layered: true });
    }
    // Windows 10 and 11 up to 23H2: a top-level WorkerW of its own.
    if let Some(worker) = found.worker_behind_icons {
        return Some(Place { parent: worker, below: None, layered: false });
    }
    found.worker_in_progman.map(|worker| Place { parent: worker, below: None, layered: false })
}

/// Explorer also has tiny helper windows of the same class.
pub fn is_screen_sized(window: Rect) -> bool {
    window.width() >= 640 && window.height() >= 480
}

/// Whether a window hides the desktop on a screen. Maximised windows stick out a few pixels.
pub fn covers(window: Rect, work: Rect) -> bool {
    const SLACK: i32 = 2;
    window.left <= work.left + SLACK
        && window.top <= work.top + SLACK
        && window.right >= work.right - SLACK
        && window.bottom >= work.bottom - SLACK
}

#[cfg(test)]
mod tests {
    use super::*;

    const PROGMAN: isize = 1;

    #[test]
    fn raised_desktop_sits_below_the_icons() {
        let found = Found {
            progman: PROGMAN,
            progman_composited: true,
            icons_in_progman: Some(2),
            worker_in_progman: Some(3),
            worker_behind_icons: None,
        };
        let expected = Some(Place { parent: PROGMAN, below: Some(2), layered: true });
        assert_eq!(place(&found), expected);
        // A stale classic layer must not win.
        assert_eq!(place(&Found { worker_behind_icons: Some(9), ..found }), expected);
    }

    #[test]
    fn classic_desktop_uses_the_worker() {
        let found = Found { progman: PROGMAN, worker_behind_icons: Some(4), ..Default::default() };
        assert_eq!(place(&found), Some(Place { parent: 4, below: None, layered: false }));
    }

    #[test]
    fn worker_inside_a_plain_progman() {
        let found = Found {
            progman: PROGMAN,
            icons_in_progman: Some(2),
            worker_in_progman: Some(3),
            ..Default::default()
        };
        assert_eq!(place(&found), Some(Place { parent: 3, below: None, layered: false }));
    }

    #[test]
    fn no_layer_yet() {
        let found = Found {
            progman: PROGMAN,
            progman_composited: true,
            icons_in_progman: Some(2),
            ..Default::default()
        };
        assert_eq!(place(&found), None);
    }

    #[test]
    fn covering() {
        let work = Rect { left: 0, top: 0, right: 1920, bottom: 1032 };
        assert!(covers(Rect { left: -8, top: -8, right: 1928, bottom: 1040 }, work));
        assert!(covers(Rect { left: 0, top: 0, right: 1920, bottom: 1080 }, work));
        assert!(!covers(Rect { left: 0, top: 0, right: 960, bottom: 1032 }, work));
        // Maximised on the other screen.
        assert!(!covers(Rect { left: 1912, top: -8, right: 3848, bottom: 1040 }, work));
        assert!(!is_screen_sized(Rect { left: 0, top: 0, right: 136, bottom: 39 }));
    }
}
