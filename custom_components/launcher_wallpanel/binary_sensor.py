"""Binary sensor platform for LauncherWallPanel."""

from __future__ import annotations

from dataclasses import dataclass

from homeassistant.components.binary_sensor import (
    BinarySensorDeviceClass,
    BinarySensorEntity,
    BinarySensorEntityDescription,
)
from homeassistant.config_entries import ConfigEntry
from homeassistant.core import HomeAssistant
from homeassistant.helpers.entity_platform import AddEntitiesCallback
from homeassistant.helpers.update_coordinator import CoordinatorEntity

from .const import DOMAIN
from .coordinator import WallPanelCoordinator


@dataclass(frozen=True, kw_only=True)
class WallPanelBinarySensorDescription(BinarySensorEntityDescription):
    """Describes a LauncherWallPanel binary sensor."""

    json_key: str


BINARY_SENSORS: tuple[WallPanelBinarySensorDescription, ...] = (
    WallPanelBinarySensorDescription(
        key="is_charging",
        translation_key="is_charging",
        name="Charging",
        json_key="is_charging",
        device_class=BinarySensorDeviceClass.BATTERY_CHARGING,
    ),
    WallPanelBinarySensorDescription(
        key="motion_detected",
        translation_key="motion_detected",
        name="Motion",
        json_key="motion_detected",
        device_class=BinarySensorDeviceClass.MOTION,
    ),
    WallPanelBinarySensorDescription(
        key="motion_camera_active",
        translation_key="motion_camera_active",
        name="Camera Active",
        json_key="motion_camera_active",
        device_class=BinarySensorDeviceClass.RUNNING,
        icon="mdi:camera",
    ),
)


async def async_setup_entry(
    hass: HomeAssistant,
    entry: ConfigEntry,
    async_add_entities: AddEntitiesCallback,
) -> None:
    coordinator: WallPanelCoordinator = hass.data[DOMAIN][entry.entry_id]
    async_add_entities(
        WallPanelBinarySensor(coordinator, description)
        for description in BINARY_SENSORS
    )


class WallPanelBinarySensor(
    CoordinatorEntity[WallPanelCoordinator], BinarySensorEntity
):
    """Representation of a LauncherWallPanel binary sensor."""

    entity_description: WallPanelBinarySensorDescription
    _attr_has_entity_name = True

    def __init__(
        self,
        coordinator: WallPanelCoordinator,
        description: WallPanelBinarySensorDescription,
    ) -> None:
        super().__init__(coordinator)
        self.entity_description = description
        self._attr_unique_id = f"{coordinator.device_id}_{description.key}"
        self._attr_device_info = coordinator.device_info

    @property
    def is_on(self) -> bool | None:
        data = self.coordinator.data or {}
        val = data.get(self.entity_description.json_key)
        return bool(val) if val is not None else None
