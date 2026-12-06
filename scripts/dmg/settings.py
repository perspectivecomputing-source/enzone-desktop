# dmgbuild settings for the Enzone drag-to-install DMG.
#
# Run through scripts/release-dmg.sh, which passes:
#   -D app=<path to Enzone.app>  -D background=<path to background.tiff>
#   -D icon=<path to volume .icns>
#
# Icon positions are icon centres in Finder points and must match
# scripts/dmg/make_background.py.

import os.path

application = defines["app"]  # noqa: F821 (injected by dmgbuild)
app_name = os.path.basename(application)

format = "UDZO"
compression_level = 9
filesystem = "HFS+"

files = [application]
symlinks = {"Applications": "/Applications"}
# No hide_extensions: it sets com.apple.FinderInfo on the bundle, which
# strict code signature verification rejects. Finder hides ".app" anyway.

icon = defines["icon"]  # noqa: F821
background = defines["background"]  # noqa: F821

show_status_bar = False
show_tab_view = False
show_toolbar = False
show_pathbar = False
show_sidebar = False
sidebar_width = 0

window_rect = ((200, 120), (660, 400))
default_view = "icon-view"
show_icon_preview = False
include_icon_view_settings = True
include_list_view_settings = False

arrange_by = None
grid_offset = (0, 0)
grid_spacing = 100
scroll_position = (0, 0)
label_pos = "bottom"
text_size = 13
icon_size = 128

icon_locations = {
    app_name: (180, 190),
    "Applications": (480, 190),
}
