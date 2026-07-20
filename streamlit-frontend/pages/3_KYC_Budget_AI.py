import streamlit as st
import pandas as pd
from api_client import get, post, ApiError, handle_auth_error
from ui import apply_theme, top_nav_hint

st.set_page_config(page_title="SmartPay KYC/Budget/AI", page_icon="🧾", layout="wide")
apply_theme()

st.title("🧾 KYC • Budget • AI")
top_nav_hint("Compliance + planning + intelligence", "KYC verification, budgeting, AI insights, analytics summaries, and ML prediction")

if not st.session_state.get("token"):
    st.warning("Please login from Home page.")
    st.stop()

t1, t2, t3, t4 = st.tabs(["KYC", "Budget", "AI Insights", "ML Category"])

with t1:
    st.subheader("KYC")
    if st.button("Load KYC Status", type="primary"):
        try:
            st.json(get("/api/kyc", st.session_state.token))
        except ApiError as e:
            if handle_auth_error(e):
                st.stop()
            st.error(str(e))

    with st.form("kyc_submit"):
        pan = st.text_input("PAN")
        phone = st.text_input("Phone")
        if st.form_submit_button("Submit KYC", type="primary"):
            try:
                st.json(post("/api/kyc/submit", {"pan": pan, "phone": phone}, st.session_state.token))
                st.info("OTP is simulated in backend logs.")
            except ApiError as e:
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))

    with st.form("kyc_otp"):
        otp = st.text_input("OTP")
        if st.form_submit_button("Verify OTP", type="primary"):
            try:
                st.json(post("/api/kyc/verify-otp", {"otp": otp}, st.session_state.token))
                st.success("KYC verified")
            except ApiError as e:
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))

with t2:
    st.subheader("Set Monthly Budget")
    with st.form("budget"):
        category = st.text_input("Category", value="FOOD")
        month = st.number_input("Month", min_value=1, max_value=12, value=3)
        year = st.number_input("Year", min_value=2024, max_value=2100, value=2026)
        limit_amount = st.number_input("Limit amount", min_value=0.01, step=0.01)
        if st.form_submit_button("Save Budget", type="primary"):
            try:
                st.json(post("/api/budgets", {
                    "category": category,
                    "month": int(month),
                    "year": int(year),
                    "limitAmount": float(limit_amount)
                }, st.session_state.token))
                st.toast("Budget updated")
            except ApiError as e:
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))

with t3:
    st.subheader("Monthly AI Insight")
    c1, c2 = st.columns([1, 1])
    if c1.button("Generate / Get Insight", type="primary"):
        try:
            insight = get("/api/insights/monthly", st.session_state.token)
            st.info(insight.get("insight", "No insight generated."))

            summary = insight.get("summary", {})
            mc1, mc2, mc3 = st.columns(3)
            mc1.metric("Income", f"₹{float(summary.get('totalIncome', 0)):.2f}")
            mc2.metric("Expense", f"₹{float(summary.get('totalExpense', 0)):.2f}")
            mc3.metric("Savings Rate", f"{float(summary.get('savingsRate', 0)):.2f}%")

            top_categories = pd.DataFrame(insight.get("topCategories", []))
            if not top_categories.empty:
                st.markdown("#### Top Categories")
                st.dataframe(top_categories, use_container_width=True, hide_index=True)

            recurring = pd.DataFrame(insight.get("recurringExpenses", []))
            if not recurring.empty:
                st.markdown("#### Recurring Expenses")
                st.dataframe(recurring, use_container_width=True, hide_index=True)

            st.markdown("#### Operational Signals")
            st.json(insight.get("operationalSignals", {}))
        except ApiError as e:
            if handle_auth_error(e):
                st.stop()
            st.error(str(e))

    if c2.button("Open Analytics Dashboard Data"):
        try:
            st.json(get("/api/analytics/dashboard", st.session_state.token))
        except ApiError as e:
            if handle_auth_error(e):
                st.stop()
            st.error(str(e))

with t4:
    st.subheader("Predict Spending Category")
    with st.form("ml_predict"):
        description = st.text_input("Description", value="Swiggy dinner order")
        merchant = st.text_input("Merchant", value="Swiggy")
        amount = st.number_input("Amount", min_value=0.0, value=250.0)
        if st.form_submit_button("Predict", type="primary"):
            try:
                st.json(post("/api/ml/predict-category", {
                    "description": description,
                    "merchant": merchant,
                    "amount": float(amount)
                }, st.session_state.token))
            except ApiError as e:
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))
