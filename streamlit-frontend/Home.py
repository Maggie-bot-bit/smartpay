import streamlit as st
from api_client import post, ApiError, API_BASE_URL
from ui import apply_theme, top_nav_hint

PASSWORD_RULE = "Password must be 8+ characters and include lowercase, uppercase, and special character."


def is_valid_password(value: str) -> bool:
    return (
        len(value) >= 8
        and any(ch.islower() for ch in value)
        and any(ch.isupper() for ch in value)
        and any(not ch.isalnum() for ch in value)
    )

st.set_page_config(page_title="SmartPay", page_icon="💳", layout="wide")
apply_theme()

if "token" not in st.session_state:
    st.session_state.token = None
if "refresh_token" not in st.session_state:
    st.session_state.refresh_token = None
if "full_name" not in st.session_state:
    st.session_state.full_name = ""

st.title("💳 SmartPay")
st.caption(f"Backend: {API_BASE_URL}")
top_nav_hint("Modern fintech UI in Streamlit", "Fast interactions • clean visual hierarchy • responsive layout")

if st.session_state.token:
    st.success(f"Logged in as {st.session_state.full_name or 'User'}")
    col1, col2 = st.columns([1, 5])
    with col1:
        if st.button("Logout", type="primary"):
            with st.spinner("Ending your session..."):
                try:
                    post("/api/auth/logout", {}, st.session_state.token)
                except Exception:
                    pass
            st.session_state.token = None
            st.session_state.refresh_token = None
            st.session_state.full_name = ""
            st.rerun()
    with col2:
        st.info("Use sidebar pages: Dashboard, Payments, KYC/Budget/AI.")
else:
    tab1, tab2 = st.tabs(["Login", "Register"])

    with tab1:
        with st.form("login", clear_on_submit=False):
            email = st.text_input("Email")
            password = st.text_input("Password", type="password")
            submit = st.form_submit_button("Login", type="primary")
            if submit:
                with st.spinner("Signing you in..."):
                    try:
                        data = post("/api/auth/login", {"email": email, "password": password})
                        st.session_state.token = data.get("accessToken")
                        st.session_state.refresh_token = data.get("refreshToken")
                        st.session_state.full_name = data.get("fullName", "")
                        st.toast("Welcome back 👋")
                        st.rerun()
                    except ApiError as e:
                        if e.status_code == 401:
                            st.error("Invalid email or password. If the backend just redeployed, your temporary demo account may have been reset — register again or use demo@smartpay.dev / password.")
                        else:
                            st.error(str(e))

    with tab2:
        with st.form("register", clear_on_submit=False):
            full_name = st.text_input("Full name")
            email = st.text_input("Email", key="r_email")
            password = st.text_input(
                "Password",
                type="password",
                key="r_password",
                help="Use 8+ characters with one lowercase letter, one uppercase letter, and one special character. Example: Smart@123"
            )
            st.caption(PASSWORD_RULE)
            submit = st.form_submit_button("Create account", type="primary")
            if submit:
                if not is_valid_password(password):
                    st.error(PASSWORD_RULE)
                else:
                    with st.spinner("Creating your account..."):
                        try:
                            data = post("/api/auth/register", {
                                "fullName": full_name,
                                "email": email,
                                "password": password
                            })
                            st.session_state.token = data.get("accessToken")
                            st.session_state.refresh_token = data.get("refreshToken")
                            st.session_state.full_name = data.get("fullName", "")
                            st.toast("Account created ✅")
                            st.rerun()
                        except ApiError as e:
                            st.error(str(e))

st.divider()
st.markdown("### Quick Start")
st.markdown("1. Start backend on port 8080  ")
st.markdown("2. Run this UI with `streamlit run Home.py`  ")
st.markdown("3. Login/Register and use sidebar pages")
