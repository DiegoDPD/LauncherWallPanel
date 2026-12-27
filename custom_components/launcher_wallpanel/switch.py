"""Switch platform for LauncherWallPanel."""

from __future__ import annotations

from typing import Any

from homeassistant.components.switch import SwitchDeviceClass, SwitchEntity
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
    async_add_entities(
        [
            WallPanelScreenSwitch(coordinator),
            WallPanelOverlaySwitch(coordinator),
            WallPanelMotionSwitch(coordinator),
        ]
    )


class _BaseWallPanelSwitch(CoordinatorEntity[WallPanelCoordinator], SwitchEntity):
    _attr_has_entity_name = True

    def __init__(self, coordinator: WallPanelCoordinator, key: str, name: str) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_{key}"
        self._attr_name = name
        self._attr_device_info = coordinator.device_info


class WallPanelScreenSwitch(_BaseWallPanelSwitch):
    """Turn the tablet screen ON or OFF."""

    _attr_device_class = SwitchDeviceClass.SWITCH
    _attr_icon = "mdi:tablet"

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator, "screen", "Screen")

    @property
    def is_on(self) -> bool | None:
        data = self.coordinator.data or {}
        val = data.get("screen_on")
        return bool(val) if val is not None else None

    async def async_turn_on(self, **kwargs: Any) -> None:
        await self.coordinator.client.async_screen_on()
        await self.coordinator.async_request_refresh()

    async def async_turn_off(self, **kwargs: Any) -> None:
        await self.coordinator.client.async_screen_off()
        await self.coordinator.async_request_refresh()


class WallPanelOverlaySwitch(_BaseWallPanelSwitch):
    """Toggle pure-black screensaver overlay."""

    _attr_icon = "mdi:monitor-off"

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator, "black_overlay", "Black Overlay")

    @property
    def is_on(self) -> bool | None:
        data = self.coordinator.data or {}
        val = data.get("black_overlay")
        return bool(val) if val is not None else None

    async def async_turn_on(self, **kwargs: Any) -> None:
        await self.coordinator.client.async_set_overlay(True)
        await self.coordinator.async_request_refresh()

    async def async_turn_off(self, **kwargs: Any) -> None:
        await self.coordinator.client.async_set_overlay(False)
        await self.coordinator.async_request_refresh()


class WallPanelMotionSwitch(_BaseWallPanelSwitch):
    """Enable or disable front-camera motion detection."""

    _attr_icon = "mdi:motion-sensor"

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator, "motion_enabled", "Camera Motion Detection")

    @property
    def is_on(self) -> bool | None:
        data = self.coordinator.data or {}
        val = data.get("motion_enabled")
        return bool(val) if val is not None else None

    async def async_turn_on(self, **kwargs: Any) -> None:
        await self.coordinator.client.async_set_motion(enabled=True)
        await self.coordinator.async_request_refresh()

    async def async_turn_off(self, **kwargs: Any) -> None:
        await self.coordinator.client.async_set_motion(enabled=False)
        await self.coordinator.async_request_refresh()
