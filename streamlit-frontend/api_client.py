import os
from typing import Any, Dict, Optional
from urllib.parse import urlencode

import requests
import streamlit as st

try:
    _secrets_api_base_url = st.secrets.get("API_BASE_URL")
except Exception:
    _secrets_api_base_url = None

API_BASE_URL = (_secrets_api_base_url or os.getenv("API_BASE_URL") or "http://localhost:8080").rstrip("/")

SESSION = requests.Session()
REQUEST_TIMEOUT_SECONDS = int(os.getenv("API_TIMEOUT_SECONDS", "60"))


class ApiError(Exception):
    def __init__(self, message: str, status_code: int | None = None):
        super().__init__(message)
        self.status_code = status_code


def clear_auth_session() -> None:
    st.session_state.token = None
    st.session_state.refresh_token = None
    st.session_state.full_name = ""


def handle_auth_error(error: ApiError) -> bool:
    if error.status_code == 401 or "User no longer exists" in str(error):
        clear_auth_session()
        st.warning("Your login session expired after the backend redeployed/reset. Please login again.")
        if st.button("Go to Login", type="primary"):
            st.switch_page("Home.py")
        return True
    return False


def _headers(token: Optional[str] = None) -> Dict[str, str]:
    h = {"Content-Type": "application/json"}
    if token:
        h["Authorization"] = f"Bearer {token}"
    return h


def _backend_hint() -> str:
    if "localhost" in API_BASE_URL or "127.0.0.1" in API_BASE_URL:
        return (
            f"Cannot reach SmartPay backend at {API_BASE_URL}. "
            "If you are running locally, start the backend with `mvn spring-boot:run`. "
            "If it is on Render free tier, wait 30-60 seconds for cold start and retry. "
            "If this is Streamlit Cloud, deploy the Spring Boot backend separately and set `API_BASE_URL` "
            "in Streamlit secrets to that public backend URL."
        )
    return (
        f"Cannot reach SmartPay backend at {API_BASE_URL}. "
        "Check that the backend is running and publicly reachable. "
        "If it is on Render free tier, wait 30-60 seconds for cold start and retry."
    )


def _request(method: str, path: str, payload: Optional[Dict[str, Any]] = None,
             token: Optional[str] = None, params: Optional[Dict[str, Any]] = None) -> Dict[str, Any] | list:
    url = f"{API_BASE_URL}{path}"
    if params:
        clean = {k: v for k, v in params.items() if v is not None and v != ""}
        if clean:
            url = f"{url}?{urlencode(clean)}"

    try:
        resp = SESSION.request(
            method,
            url,
            json=payload,
            headers=_headers(token),
            timeout=REQUEST_TIMEOUT_SECONDS,
        )
    except requests.Timeout as exc:
        raise ApiError(f"Request timed out after {REQUEST_TIMEOUT_SECONDS}s. {_backend_hint()}") from exc
    except requests.RequestException as exc:
        raise ApiError(_backend_hint()) from exc

    data = {}
    try:
        data = resp.json()
    except Exception:
        pass

    if resp.status_code >= 400:
        if isinstance(data, dict):
            raise ApiError(data.get("message") or data.get("error") or f"HTTP {resp.status_code}", resp.status_code)
        raise ApiError(f"HTTP {resp.status_code}", resp.status_code)
    return data


def post(path: str, payload: Dict[str, Any], token: Optional[str] = None) -> Dict[str, Any]:
    return _request("POST", path, payload=payload, token=token)


def patch(path: str, payload: Dict[str, Any], token: Optional[str] = None) -> Dict[str, Any]:
    return _request("PATCH", path, payload=payload, token=token)


def get(path: str, token: Optional[str] = None, params: Optional[Dict[str, Any]] = None) -> Dict[str, Any] | list:
    return _request("GET", path, token=token, params=params)
