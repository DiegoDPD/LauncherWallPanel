"""The LauncherWallPanel Home Assistant integration."""

from __future__ import annotations

from pathlib import Path
import voluptuous as vol

from homeassistant.components.http import StaticPathConfig
from homeassistant.config_entries import ConfigEntry
from homeassistant.const import CONF_HOST, CONF_NAME, CONF_PORT
from homeassistant.core import HomeAssistant, ServiceCall
from homeassistant.helpers import config_validation as cv, device_registry as dr
from homeassistant.helpers.aiohttp_client import async_get_clientsession

from .api import WallPanelApiClient
from .const import (
    ATTR_SAVE,
    ATTR_URL,
    CONF_API_KEY,
    CONF_SCAN_INTERVAL,
    DEFAULT_PORT,
    DEFAULT_SCAN_INTERVAL,
    DOMAIN,
    PLATFORMS,
    SERVICE_LOAD_URL,
)
from .coordinator import WallPanelCoordinator

SERVICE_LOAD_URL_SCHEMA = vol.Schema(
    {
        vol.Optional("device_id"): cv.string,
        vol.Required(ATTR_URL): cv.url,
        vol.Optional(ATTR_SAVE, default=False): cv.boolean,
    }
)


async def async_setup_entry(hass: HomeAssistant, entry: ConfigEntry) -> bool:
    """Set up LauncherWallPanel from a config entry."""
    host = entry.data[CONF_HOST]
    port = entry.data.get(CONF_PORT, DEFAULT_PORT)
    api_key = entry.data.get(CONF_API_KEY, "")
    device_id = entry.data.get("device_id", entry.unique_id or entry.entry_id)
    device_name = entry.data.get(CONF_NAME, entry.title)
    scan_interval = entry.options.get(CONF_SCAN_INTERVAL, DEFAULT_SCAN_INTERVAL)

    session = async_get_clientsession(hass)
    client = WallPanelApiClient(session, host, port, api_key)

    coordinator = WallPanelCoordinator(
        hass=hass,
        client=client,
        device_id=device_id,
        device_name=device_name,
        scan_interval=scan_interval,
    )
    await coordinator.async_config_entry_first_refresh()

    hass.data.setdefault(DOMAIN, {})[entry.entry_id] = coordinator

    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    entry.async_on_unload(entry.add_update_listener(_async_reload_entry))

    await _async_register_frontend(hass)
    _async_register_services(hass)
    return True


async def async_unload_entry(hass: HomeAssistant, entry: ConfigEntry) -> bool:
    """Unload a LauncherWallPanel config entry."""
    unload_ok = await hass.config_entries.async_unload_platforms(entry, PLATFORMS)
    if unload_ok:
        hass.data[DOMAIN].pop(entry.entry_id, None)
        if not hass.data[DOMAIN]:
            hass.services.async_remove(DOMAIN, SERVICE_LOAD_URL)
    return unload_ok


async def _async_reload_entry(hass: HomeAssistant, entry: ConfigEntry) -> None:
    """Reload entry when options change."""
    await hass.config_entries.async_reload(entry.entry_id)


async def _async_register_frontend(hass: HomeAssistant) -> None:
    """Serve the bundled Lovelace pill card JS statically."""
    key = f"{DOMAIN}_frontend_registered"
    if hass.data.get(key):
        return
    www_dir = Path(__file__).parent / "www"
    if www_dir.is_dir():
        await hass.http.async_register_static_paths(
            [
                StaticPathConfig(
                    "/launcher_wallpanel_static",
                    str(www_dir),
                    cache_headers=False,
                )
            ]
        )
        hass.data[key] = True


def _async_register_services(hass: HomeAssistant) -> None:
    """Register domain services once."""
    if hass.services.has_service(DOMAIN, SERVICE_LOAD_URL):
        return

    async def handle_load_url(call: ServiceCall) -> None:
        url = call.data[ATTR_URL]
        save = call.data.get(ATTR_SAVE, False)
        target_device_id = call.data.get("device_id")

        coordinators: dict[str, WallPanelCoordinator] = hass.data.get(DOMAIN, {})
        if target_device_id:
            dev_reg = dr.async_get(hass)
            device = dev_reg.async_get(target_device_id)
            if device:
                for entry_id in device.config_entries:
                    coord = coordinators.get(entry_id)
                    if coord:
                        await coord.client.async_load_url(url, save=save)
                        await coord.async_request_refresh()
                return

        for coord in coordinators.values():
            await coord.client.async_load_url(url, save=save)
            await coord.async_request_refresh()

    hass.services.async_register(
        DOMAIN,
        SERVICE_LOAD_URL,
        handle_load_url,
        schema=SERVICE_LOAD_URL_SCHEMA,
    )
