"""Button platform for LauncherWallPanel."""

from __future__ import annotations

from homeassistant.components.button import ButtonEntity
from homeassistant.config_entries import ConfigEntry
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
    async_add_entities([WallPanelReloadButton(coordinator)])


class WallPanelReloadButton(CoordinatorEntity[WallPanelCoordinator], ButtonEntity):
    """Button to reload the current dashboard in the tablet WebView."""

    _attr_has_entity_name = True
    _attr_name = "Reload Dashboard"
    _attr_icon = "mdi:refresh"

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_reload"
        self._attr_device_info = coordinator.device_info

    async def async_press(self) -> None:
        await self.coordinator.client.async_reload()
