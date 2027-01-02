"""Number platform (sliders) for LauncherWallPanel."""

from __future__ import annotations

from homeassistant.components.number import NumberEntity, NumberMode
from homeassistant.config_entries import ConfigEntry
from homeassistant.const import PERCENTAGE, EntityCategory, UnitOfTime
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
            WallPanelBrightnessNumber(coordinator),
            WallPanelMotionSensitivityNumber(coordinator),
            WallPanelAutoOffMinutesNumber(coordinator),
            WallPanelAutoDimMinutesNumber(coordinator),
            WallPanelAutoDimLevelNumber(coordinator),
        ]
    )


class WallPanelBrightnessNumber(CoordinatorEntity[WallPanelCoordinator], NumberEntity):
    """Slider to adjust tablet screen brightness (0-100%)."""

    _attr_has_entity_name = True
    _attr_name = "Screen Brightness"
    _attr_icon = "mdi:brightness-6"
    _attr_native_min_value = 0
    _attr_native_max_value = 100
    _attr_native_step = 1
    _attr_native_unit_of_measurement = PERCENTAGE
    _attr_mode = NumberMode.SLIDER

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_brightness"
        self._attr_device_info = coordinator.device_info

    @property
    def native_value(self) -> float | None:
        data = self.coordinator.data or {}
        val = data.get("brightness")
        return float(val) if val is not None else None

    async def async_set_native_value(self, value: float) -> None:
        await self.coordinator.client.async_set_brightness(int(round(value)))
        await self.coordinator.async_request_refresh()


class WallPanelMotionSensitivityNumber(
    CoordinatorEntity[WallPanelCoordinator], NumberEntity
):
    """Slider to tune front-camera motion sensitivity (1-100)."""

    _attr_has_entity_name = True
    _attr_name = "Motion Sensitivity"
    _attr_icon = "mdi:tune-variant"
    _attr_native_min_value = 1
    _attr_native_max_value = 100
    _attr_native_step = 1
    _attr_mode = NumberMode.SLIDER

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_motion_sensitivity"
        self._attr_device_info = coordinator.device_info

    @property
    def native_value(self) -> float | None:
        data = self.coordinator.data or {}
        val = data.get("motion_sensitivity")
        return float(val) if val is not None else None

    async def async_set_native_value(self, value: float) -> None:
        await self.coordinator.client.async_set_motion(sensitivity=int(round(value)))
        await self.coordinator.async_request_refresh()


class WallPanelAutoOffMinutesNumber(
    CoordinatorEntity[WallPanelCoordinator], NumberEntity
):
    """Minutes of inactivity before tablet turns screen off (when Auto Screen Off is enabled)."""

    _attr_has_entity_name = True
    _attr_name = "Auto Off Delay"
    _attr_icon = "mdi:timer-outline"
    _attr_entity_category = EntityCategory.CONFIG
    _attr_native_min_value = 1
    _attr_native_max_value = 120
    _attr_native_step = 1
    _attr_native_unit_of_measurement = UnitOfTime.MINUTES
    _attr_mode = NumberMode.BOX

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_auto_off_minutes"
        self._attr_device_info = coordinator.device_info

    @property
    def native_value(self) -> float | None:
        data = self.coordinator.data or {}
        val = data.get("auto_off_minutes")
        return float(val) if val is not None else None

    async def async_set_native_value(self, value: float) -> None:
        await self.coordinator.client.async_set_motion(auto_off_minutes=int(round(value)))
        await self.coordinator.async_request_refresh()


class WallPanelAutoDimMinutesNumber(
    CoordinatorEntity[WallPanelCoordinator], NumberEntity
):
    """Minutes of inactivity before tablet dims the screen (when Auto Dimmer is enabled)."""

    _attr_has_entity_name = True
    _attr_name = "Auto Dim Delay"
    _attr_icon = "mdi:timer-sand"
    _attr_entity_category = EntityCategory.CONFIG
    _attr_native_min_value = 1
    _attr_native_max_value = 60
    _attr_native_step = 1
    _attr_native_unit_of_measurement = UnitOfTime.MINUTES
    _attr_mode = NumberMode.BOX

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_auto_dim_minutes"
        self._attr_device_info = coordinator.device_info

    @property
    def native_value(self) -> float | None:
        data = self.coordinator.data or {}
        val = data.get("auto_dim_minutes")
        return float(val) if val is not None else None

    async def async_set_native_value(self, value: float) -> None:
        await self.coordinator.client.async_set_motion(auto_dim_minutes=int(round(value)))
        await self.coordinator.async_request_refresh()


class WallPanelAutoDimLevelNumber(
    CoordinatorEntity[WallPanelCoordinator], NumberEntity
):
    """Target brightness level for tablet-side Auto Dimmer (1-50%)."""

    _attr_has_entity_name = True
    _attr_name = "Auto Dim Brightness"
    _attr_icon = "mdi:brightness-3"
    _attr_entity_category = EntityCategory.CONFIG
    _attr_native_min_value = 1
    _attr_native_max_value = 50
    _attr_native_step = 1
    _attr_native_unit_of_measurement = PERCENTAGE
    _attr_mode = NumberMode.SLIDER

    def __init__(self, coordinator: WallPanelCoordinator) -> None:
        super().__init__(coordinator)
        self._attr_unique_id = f"{coordinator.device_id}_auto_dim_level"
        self._attr_device_info = coordinator.device_info

    @property
    def native_value(self) -> float | None:
        data = self.coordinator.data or {}
        val = data.get("auto_dim_level")
        return float(val) if val is not None else None

    async def async_set_native_value(self, value: float) -> None:
        await self.coordinator.client.async_set_motion(auto_dim_level=int(round(value)))
        await self.coordinator.async_request_refresh()
