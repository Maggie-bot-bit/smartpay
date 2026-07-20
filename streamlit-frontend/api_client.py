import os
import requests
import streamlit as st
from typing import Any, Dict, Optional
from urllib.parse import urlencode

try:
    _secrets_api_base_url = st.secrets.get("API_BASE_URL")
except Exception:
    _secrets_api_base_url = None

API_BASE_URL = (_secrets_api_base_url or os.getenv("API_BASE_URL") or "http://localhost:8080").rstrip("/")

SESSION = requests.Session()


class ApiError(Exception):
    pass


def _headers(token: Optional[str] = None) -> Dict[str, str]:
    h = {"Content-Type": "application/json"}
    if token:
        h["Authorization"] = f"Bearer {token}"
    return h


def post(path: str, payload: Dict[str, Any], token: Optional[str] = None) -> Dict[str, Any]:
    resp = SESSION.post(f"{API_BASE_URL}{path}", json=payload, headers=_headers(token), timeout=20)
    data = {}
    try:
        data = resp.json()
    except Exception:
        pass
    if resp.status_code >= 400:
        raise ApiError(data.get("message") or data.get("error") or f"HTTP {resp.status_code}")
    return data


def patch(path: str, payload: Dict[str, Any], token: Optional[str] = None) -> Dict[str, Any]:
    resp = SESSION.patch(f"{API_BASE_URL}{path}", json=payload, headers=_headers(token), timeout=20)
    data = {}
    try:
        data = resp.json()
    except Exception:
        pass
    if resp.status_code >= 400:
        raise ApiError(data.get("message") or data.get("error") or f"HTTP {resp.status_code}")
    return data


def get(path: str, token: Optional[str] = None, params: Optional[Dict[str, Any]] = None) -> Dict[str, Any] | list:
    url = f"{API_BASE_URL}{path}"
    if params:
        clean = {k: v for k, v in params.items() if v is not None and v != ""}
        if clean:
            url = f"{url}?{urlencode(clean)}"
    resp = SESSION.get(url, headers=_headers(token), timeout=20)
    data = {}
    try:
        data = resp.json()
    except Exception:
        pass
    if resp.status_code >= 400:
        raise ApiError(data.get("message") or data.get("error") or f"HTTP {resp.status_code}")
    return data
