"""DataUpdateCoordinator for LauncherWallPanel."""

from __future__ import annotations

from datetime import timedelta
import logging
from typing import Any

from homeassistant.core import HomeAssistant
from homeassistant.helpers.device_registry import DeviceInfo
from homeassistant.helpers.update_coordinator import DataUpdateCoordinator, UpdateFailed

from .api import WallPanelApiClient, WallPanelAuthError, WallPanelConnectionError
from .const import DOMAIN

_LOGGER = logging.getLogger(__name__)


class WallPanelCoordinator(DataUpdateCoordinator[dict[str, Any]]):
    """Coordinator that polls GET /status from the LauncherWallPanel tablet."""

    def __init__(
        self,
        hass: HomeAssistant,
        client: WallPanelApiClient,
        device_id: str,
        device_name: str,
        scan_interval: int,
    ) -> None:
        super().__init__(
            hass,
            _LOGGER,
            name=f"{DOMAIN}_{device_id}",
            update_interval=timedelta(seconds=scan_interval),
        )
        self.client = client
        self.device_id = device_id
        self.device_name = device_name

    async def _async_update_data(self) -> dict[str, Any]:
        try:
            return await self.client.async_get_status()
        except (WallPanelConnectionError, WallPanelAuthError) as err:
            raise UpdateFailed(f"Error communicating with LauncherWallPanel: {err}") from err

    @property
    def device_info(self) -> DeviceInfo:
        data = self.data or {}
        manufacturer = data.get("manufacturer") or "Android"
        model = data.get("model") or "WallPanel Tablet"
        version = data.get("version") or "unknown"
        android_ver = data.get("android_version")
        sw_version = f"{version} (Android {android_ver})" if android_ver else str(version)

        return DeviceInfo(
            identifiers={(DOMAIN, self.device_id)},
            name=self.device_name,
            manufacturer=manufacturer,
            model=model,
            sw_version=sw_version,
            configuration_url=f"{self.client.base_url}/status",
        )
