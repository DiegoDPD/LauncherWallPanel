"""Async HTTP client for LauncherWallPanel."""

from __future__ import annotations

import asyncio
from typing import Any

import aiohttp


class WallPanelConnectionError(Exception):
    """Raised when the tablet cannot be reached."""


class WallPanelAuthError(Exception):
    """Raised when the API key is invalid."""


class WallPanelApiClient:
    """Thin async client for the LauncherWallPanel local HTTP API."""

    def __init__(
        self,
        session: aiohttp.ClientSession,
        host: str,
        port: int = 8080,
        api_key: str = "",
    ) -> None:
        self._session = session
        self._base_url = f"http://{host}:{port}"
        self._api_key = api_key.strip()

    @property
    def base_url(self) -> str:
        return self._base_url

    def _headers(self) -> dict[str, str]:
        headers: dict[str, str] = {"Accept": "application/json"}
        if self._api_key:
            headers["X-API-Key"] = self._api_key
        return headers

    async def _request(
        self,
        method: str,
        path: str,
        payload: dict[str, Any] | None = None,
    ) -> dict[str, Any]:
        url = f"{self._base_url}{path}"
        try:
            async with asyncio.timeout(10):
                async with self._session.request(
                    method,
                    url,
                    json=payload,
                    headers=self._headers(),
                ) as resp:
                    if resp.status == 401:
                        raise WallPanelAuthError("Invalid API key")
                    if resp.status >= 400:
                        text = await resp.text()
                        raise WallPanelConnectionError(f"HTTP {resp.status}: {text}")
                    return await resp.json(content_type=None)
        except WallPanelAuthError:
            raise
        except (aiohttp.ClientError, TimeoutError, OSError) as err:
            raise WallPanelConnectionError(str(err)) from err

    async def async_get_status(self) -> dict[str, Any]:
        return await self._request("GET", "/status")

    async def async_screen_on(self) -> dict[str, Any]:
        return await self._request("POST", "/screen/on")

    async def async_screen_off(self) -> dict[str, Any]:
        return await self._request("POST", "/screen/off")

    async def async_set_brightness(self, level: int) -> dict[str, Any]:
        return await self._request("POST", "/brightness", {"level": int(level)})

    async def async_reload(self) -> dict[str, Any]:
        return await self._request("POST", "/reload")

    async def async_load_url(self, url: str, save: bool = False) -> dict[str, Any]:
        return await self._request("POST", "/url", {"url": url, "save": save})

    async def async_set_overlay(self, enabled: bool) -> dict[str, Any]:
        return await self._request("POST", "/overlay", {"enabled": enabled})

    async def async_set_motion(
        self,
        *,
        enabled: bool | None = None,
        sensitivity: int | None = None,
        wake_screen: bool | None = None,
        auto_off_enabled: bool | None = None,
        auto_off_minutes: int | None = None,
        auto_dim_enabled: bool | None = None,
        auto_dim_minutes: int | None = None,
        auto_dim_level: int | None = None,
    ) -> dict[str, Any]:
        payload: dict[str, Any] = {}
        if enabled is not None:
            payload["enabled"] = enabled
        if sensitivity is not None:
            payload["sensitivity"] = int(sensitivity)
        if wake_screen is not None:
            payload["wake_screen"] = wake_screen
        if auto_off_enabled is not None:
            payload["auto_off_enabled"] = auto_off_enabled
        if auto_off_minutes is not None:
            payload["auto_off_minutes"] = int(auto_off_minutes)
        if auto_dim_enabled is not None:
            payload["auto_dim_enabled"] = auto_dim_enabled
        if auto_dim_minutes is not None:
            payload["auto_dim_minutes"] = int(auto_dim_minutes)
        if auto_dim_level is not None:
            payload["auto_dim_level"] = int(auto_dim_level)
        return await self._request("POST", "/motion", payload)
