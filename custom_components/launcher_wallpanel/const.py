"""Constants for the LauncherWallPanel integration."""

DOMAIN = "launcher_wallpanel"

CONF_API_KEY = "api_key"
CONF_SCAN_INTERVAL = "scan_interval"

DEFAULT_PORT = 8080
DEFAULT_SCAN_INTERVAL = 15

SERVICE_LOAD_URL = "load_url"
ATTR_URL = "url"
ATTR_SAVE = "save"

PLATFORMS = [
    "sensor",
    "binary_sensor",
    "switch",
    "number",
    "button",
    "text",
]
