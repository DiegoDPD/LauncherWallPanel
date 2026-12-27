"""Config flow for LauncherWallPanel integration."""

from __future__ import annotations

from typing import Any

import voluptuous as vol

from homeassistant import config_entries
from homeassistant.const import CONF_HOST, CONF_NAME, CONF_PORT
from homeassistant.core import callback
from homeassistant.data_entry_flow import FlowResult
from homeassistant.helpers.aiohttp_client import async_get_clientsession
from homeassistant.helpers.service_info.zeroconf import ZeroconfServiceInfo

from .api import WallPanelApiClient, WallPanelAuthError, WallPanelConnectionError
from .const import (
    CONF_API_KEY,
    CONF_SCAN_INTERVAL,
    DEFAULT_PORT,
    DEFAULT_SCAN_INTERVAL,
    DOMAIN,
)


class LauncherWallPanelConfigFlow(config_entries.ConfigFlow, domain=DOMAIN):
    """Handle a config flow for LauncherWallPanel."""

    VERSION = 1

    def __init__(self) -> None:
        self._discovered_host: str | None = None
        self._discovered_port: int = DEFAULT_PORT
        self._discovered_name: str = "LauncherWallPanel"
        self._discovered_device_id: str | None = None

    async def async_step_user(
        self, user_input: dict[str, Any] | None = None
    ) -> FlowResult:
        errors: dict[str, str] = {}

        if user_input is not None:
            host = user_input[CONF_HOST].strip()
            port = int(user_input[CONF_PORT])
            api_key = user_input.get(CONF_API_KEY, "").strip()
            scan_interval = int(user_input.get(CONF_SCAN_INTERVAL, DEFAULT_SCAN_INTERVAL))

            session = async_get_clientsession(self.hass)
            client = WallPanelApiClient(session, host, port, api_key)

            try:
                status = await client.async_get_status()
            except WallPanelAuthError:
                errors["base"] = "invalid_auth"
            except WallPanelConnectionError:
                errors["base"] = "cannot_connect"
            except Exception:
                errors["base"] = "unknown"
            else:
                device_id = status.get("device_id") or f"{host}_{port}"
                await self.async_set_unique_id(device_id)
                self._abort_if_unique_id_configured(
                    updates={CONF_HOST: host, CONF_PORT: port}
                )

                default_title = status.get("model") or f"WallPanel ({host})"
                title = user_input.get(CONF_NAME, "").strip() or default_title

                return self.async_create_entry(
                    title=title,
                    data={
                        CONF_HOST: host,
                        CONF_PORT: port,
                        CONF_API_KEY: api_key,
                        CONF_NAME: title,
                        "device_id": device_id,
                    },
                    options={
                        CONF_SCAN_INTERVAL: scan_interval,
                    },
                )

        schema = vol.Schema(
            {
                vol.Required(CONF_HOST): str,
                vol.Required(CONF_PORT, default=DEFAULT_PORT): vol.All(
                    vol.Coerce(int), vol.Range(min=1024, max=65535)
                ),
                vol.Optional(CONF_NAME, default=""): str,
                vol.Optional(CONF_API_KEY, default=""): str,
                vol.Optional(
                    CONF_SCAN_INTERVAL, default=DEFAULT_SCAN_INTERVAL
                ): vol.All(vol.Coerce(int), vol.Range(min=5, max=300)),
            }
        )

        return self.async_show_form(step_id="user", data_schema=schema, errors=errors)

    async def async_step_zeroconf(
        self, discovery_info: ZeroconfServiceInfo
    ) -> FlowResult:
        """Handle Zeroconf / mDNS discovery from the tablet."""
        host = discovery_info.host
        port = discovery_info.port or DEFAULT_PORT
        props = discovery_info.properties or {}

        device_id = props.get("device_id")
        model = props.get("model") or discovery_info.name.split(".")[0]
        if not device_id:
            device_id = f"{host}_{port}"

        await self.async_set_unique_id(device_id)
        self._abort_if_unique_id_configured(
            updates={CONF_HOST: host, CONF_PORT: port}
        )

        self._discovered_host = host
        self._discovered_port = port
        self._discovered_name = f"WallPanel {model}"
        self._discovered_device_id = device_id

        self.context["title_placeholders"] = {
            "name": self._discovered_name,
            "host": host,
        }
        return await self.async_step_zeroconf_confirm()

    async def async_step_zeroconf_confirm(
        self, user_input: dict[str, Any] | None = None
    ) -> FlowResult:
        """Confirm adding a discovered LauncherWallPanel tablet."""
        errors: dict[str, str] = {}
        assert self._discovered_host is not None

        if user_input is not None:
            api_key = user_input.get(CONF_API_KEY, "").strip()
            title = user_input.get(CONF_NAME, "").strip() or self._discovered_name
            session = async_get_clientsession(self.hass)
            client = WallPanelApiClient(
                session, self._discovered_host, self._discovered_port, api_key
            )
            try:
                status = await client.async_get_status()
            except WallPanelAuthError:
                errors["base"] = "invalid_auth"
            except WallPanelConnectionError:
                errors["base"] = "cannot_connect"
            except Exception:
                errors["base"] = "unknown"
            else:
                device_id = (
                    status.get("device_id")
                    or self._discovered_device_id
                    or f"{self._discovered_host}_{self._discovered_port}"
                )
                return self.async_create_entry(
                    title=title,
                    data={
                        CONF_HOST: self._discovered_host,
                        CONF_PORT: self._discovered_port,
                        CONF_API_KEY: api_key,
                        CONF_NAME: title,
                        "device_id": device_id,
                    },
                    options={
                        CONF_SCAN_INTERVAL: DEFAULT_SCAN_INTERVAL,
                    },
                )

        schema = vol.Schema(
            {
                vol.Required(CONF_NAME, default=self._discovered_name): str,
                vol.Optional(CONF_API_KEY, default=""): str,
            }
        )

        return self.async_show_form(
            step_id="zeroconf_confirm",
            data_schema=schema,
            description_placeholders={
                "name": self._discovered_name,
                "host": self._discovered_host,
                "port": str(self._discovered_port),
            },
            errors=errors,
        )

    @staticmethod
    @callback
    def async_get_options_flow(
        config_entry: config_entries.ConfigEntry,
    ) -> LauncherWallPanelOptionsFlow:
        return LauncherWallPanelOptionsFlow(config_entry)


class LauncherWallPanelOptionsFlow(config_entries.OptionsFlow):
    """Handle options flow for LauncherWallPanel."""

    def __init__(self, config_entry: config_entries.ConfigEntry) -> None:
        self._entry = config_entry

    async def async_step_init(
        self, user_input: dict[str, Any] | None = None
    ) -> FlowResult:
        if user_input is not None:
            return self.async_create_entry(title="", data=user_input)

        current_interval = self._entry.options.get(
            CONF_SCAN_INTERVAL, DEFAULT_SCAN_INTERVAL
        )
        schema = vol.Schema(
            {
                vol.Required(
                    CONF_SCAN_INTERVAL, default=current_interval
                ): vol.All(vol.Coerce(int), vol.Range(min=5, max=300)),
            }
        )
        return self.async_show_form(step_id="init", data_schema=schema)
