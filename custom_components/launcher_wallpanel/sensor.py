"""Sensor platform for LauncherWallPanel."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Any

from homeassistant.components.sensor import (
    SensorDeviceClass,
    SensorEntity,
    SensorEntityDescription,
    SensorStateClass,
)
from homeassistant.config_entries import ConfigEntry
from homeassistant.const import (
    PERCENTAGE,
    SIGNAL_STRENGTH_DECIBELS_MILLIWATT,
    EntityCategory,
    UnitOfTemperature,
)
from homeassistant.core import HomeAssistant
from homeassistant.helpers.entity_platform import AddEntitiesCallback
from homeassistant.helpers.update_coordinator import CoordinatorEntity

from .const import DOMAIN
from .coordinator import WallPanelCoordinator


@dataclass(frozen=True, kw_only=True)
class WallPanelSensorDescription(SensorEntityDescription):
    """Describes a LauncherWallPanel sensor."""

    json_key: str


SENSORS: tuple[WallPanelSensorDescription, ...] = (
    WallPanelSensorDescription(
        key="battery_level",
        translation_key="battery_level",
        name="Battery",
        json_key="battery_level",
        device_class=SensorDeviceClass.BATTERY,
        state_class=SensorStateClass.MEASUREMENT,
        native_unit_of_measurement=PERCENTAGE,
    ),
    WallPanelSensorDescription(
        key="battery_temp",
        translation_key="battery_temp",
        name="Battery Temperature",
        json_key="battery_temp_c",
        device_class=SensorDeviceClass.TEMPERATURE,
        state_class=SensorStateClass.MEASUREMENT,
        native_unit_of_measurement=UnitOfTemperature.CELSIUS,
    ),
    WallPanelSensorDescription(
        key="charge_type",
        translation_key="charge_type",
        name="Charge Type",
        json_key="charge_type",
        icon="mdi:power-plug",
    ),
    WallPanelSensorDescription(
        key="wifi_rssi",
        translation_key="wifi_rssi",
        name="Wi-Fi Signal",
        json_key="wifi_rssi",
        device_class=SensorDeviceClass.SIGNAL_STRENGTH,
        state_class=SensorStateClass.MEASUREMENT,
        native_unit_of_measurement=SIGNAL_STRENGTH_DECIBELS_MILLIWATT,
    ),
    WallPanelSensorDescription(
        key="current_url",
        translation_key="current_url",
        name="Current URL",
        json_key="current_url",
        icon="mdi:web",
        entity_category=EntityCategory.DIAGNOSTIC,
    ),
)


async def async_setup_entry(
    hass: HomeAssistant,
    entry: ConfigEntry,
    async_add_entities: AddEntitiesCallback,
) -> None:
    coordinator: WallPanelCoordinator = hass.data[DOMAIN][entry.entry_id]
    async_add_entities(
        WallPanelSensor(coordinator, description) for description in SENSORS
    )


class WallPanelSensor(CoordinatorEntity[WallPanelCoordinator], SensorEntity):
    """Representation of a LauncherWallPanel sensor."""

    entity_description: WallPanelSensorDescription
    _attr_has_entity_name = True

    def __init__(
        self,
        coordinator: WallPanelCoordinator,
        description: WallPanelSensorDescription,
    ) -> None:
        super().__init__(coordinator)
        self.entity_description = description
        self._attr_unique_id = f"{coordinator.device_id}_{description.key}"
        self._attr_device_info = coordinator.device_info

    @property
    def native_value(self) -> Any:
        data = self.coordinator.data or {}
        return data.get(self.entity_description.json_key)
