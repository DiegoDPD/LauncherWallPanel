"""Text platform for LauncherWallPanel (editable Dashboard URL)."""

from __future__ import annotations

from urllib.parse import urlsplit

from homeassistant.components.text import TextEntity, TextMode
from homeassistant.config_entries import ConfigEntry
from homeassistant.const import EntityCategory
from homeassistant.core import HomeAssistant
from homeassistant.helpers.entity_platform import AddEntitiesCallback
from homeassistant.helpers.update_coordinator import CoordinatorEntity

from .const import DOMAIN
from .coordinator import WallPanelCoordinator


async def async_setup_entry(
    hass: HomeAssistant,
    entry: ConfigEntry,
    async_add_entities: AddEntitiesCallback,
) -> None:
    coordinator: WallPanelCoordinator = hass.data[DOMAIN][entry.entry_id]
    async_add_entities([WallPanelDashboardUrlText(coordinator)])


class WallPanelDashboardUrlText(CoordinatorEntity[WallPanelCoordinator], TextEntity):
    """Editable Dashboard URL control that loads and saves the URL on the tablet."""

    _attr_has_entity_name = True
    _attr_name = "Dashboard URL"
    _attr_icon = "mdi:view-dashboard-edit"
    _attr_entity_category = EntityCategory.CONFIG
    _attr_mode = TextMode.TEXT
    _attr_native_min = 1
    _attr_native_max = 512

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_dashboard_url"
        self._attr_device_info = coordinator.device_info

    @property
    def native_value(self) -> str | None:
        data = self.coordinator.data or {}
        url = data.get("current_url")
        return str(url) if url is not None else ""

    async def async_set_value(self, value: str) -> None:
        raw = value.strip()
        if not raw:
            return

        resolved = raw
        if raw.startswith("/"):
            # Resolve relative path against current URL origin or HA internal URL
            current = (self.coordinator.data or {}).get("current_url") or ""
            base = ""
            if current.startswith(("http://", "https://")):
                parsed = urlsplit(current)
                base = f"{parsed.scheme}://{parsed.netloc}"
            elif self.hass.config.internal_url:
                base = self.hass.config.internal_url.rstrip("/")
            if base:
                resolved = f"{base}{raw}"

        await self.coordinator.client.async_load_url(resolved, save=True)
        await self.coordinator.async_request_refresh()
