import streamlit as st
import pandas as pd
import plotly.express as px
from api_client import get, ApiError, handle_auth_error
from ui import apply_theme, top_nav_hint

st.set_page_config(page_title="SmartPay Dashboard", page_icon="📊", layout="wide")
apply_theme()

st.title("📊 SmartPay Analytics Dashboard")
top_nav_hint("Operational + financial intelligence", "Cashflow, categories, trends, recurring spend, and live risk signals")

if not st.session_state.get("token"):
    st.warning("Please login from Home page.")
    st.stop()

@st.cache_data(ttl=20, show_spinner=False)
def load_all(_token: str):
    return {
        "finance": get("/api/finance/dashboard", _token),
        "analytics": get("/api/analytics/dashboard", _token),
        "insight": get("/api/insights/monthly", _token),
        "transfers": get("/api/payments/transfers", _token, params={"status": "PENDING"}),
    }

c_refresh, c_space = st.columns([1, 5])
with c_refresh:
    if st.button("Refresh", type="primary"):
        load_all.clear()

with st.spinner("Loading dashboard..."):
    try:
        data = load_all(st.session_state.token)
    except ApiError as e:
        if handle_auth_error(e):
            st.stop()
        st.error(str(e))
        st.stop()

finance = data["finance"]
analytics = data["analytics"]
insight = data["insight"]
summary = analytics.get("summary", {})
ops = analytics.get("operationalSignals", {})
pending = data["transfers"].get("count", 0)

m1, m2, m3, m4 = st.columns(4)
m1.metric("Total Balance", f"₹{float(finance.get('totalBalance', 0)):.2f}")
m2.metric("Monthly Income", f"₹{float(summary.get('totalIncome', 0)):.2f}")
m3.metric("Monthly Expense", f"₹{float(summary.get('totalExpense', 0)):.2f}")
m4.metric("Savings Rate", f"{float(summary.get('savingsRate', 0)):.2f}%")

m5, m6, m7, m8 = st.columns(4)
m5.metric("Net Cashflow", f"₹{float(summary.get('netCashflow', 0)):.2f}")
m6.metric("Accounts", finance.get("accountCount", 0))
m7.metric("Transactions", finance.get("transactionCount", 0))
m8.metric("Pending Transfers", pending)

st.subheader("AI Financial Insight")
st.info(insight.get("insight", "No insight available yet."))

left, right = st.columns([1.3, 1])

with left:
    st.subheader("Monthly Trend")
    trend = analytics.get("monthlyTrend", [])
    if trend:
        trend_df = pd.DataFrame(trend)
        trend_long = trend_df.melt(id_vars=["period"], value_vars=["income", "expense", "net"],
                                   var_name="metric", value_name="amount")
        fig = px.line(trend_long, x="period", y="amount", color="metric", markers=True,
                      title="Income vs Expense vs Net")
        st.plotly_chart(fig, use_container_width=True)
    else:
        st.info("No trend data yet")

    st.subheader("Category Breakdown")
    categories = analytics.get("categoryBreakdown", [])
    if categories:
        cdf = pd.DataFrame(categories)
        fig = px.pie(cdf, names="category", values="amount", hole=0.45, title="Expense Composition")
        st.plotly_chart(fig, use_container_width=True)
        st.dataframe(cdf, use_container_width=True, hide_index=True)
    else:
        st.info("No category data yet")

with right:
    st.subheader("Top Merchants")
    merchants = analytics.get("topMerchants", [])
    if merchants:
        mdf = pd.DataFrame(merchants)
        fig = px.bar(mdf, x="amount", y="merchant", orientation="h", title="Top Spend Destinations")
        fig.update_layout(yaxis={"categoryorder": "total ascending"})
        st.plotly_chart(fig, use_container_width=True)
        st.dataframe(mdf, use_container_width=True, hide_index=True)
    else:
        st.info("No merchant patterns yet")

    st.subheader("Recurring Expenses")
    recurring = analytics.get("recurringExpenses", [])
    if recurring:
        rdf = pd.DataFrame(recurring)
        st.dataframe(rdf, use_container_width=True, hide_index=True)
    else:
        st.info("No recurring expenses detected")

st.subheader("Operational Signals")
ops_cols = st.columns(3)
ops_cols[0].metric("Top Spend Category", ops.get("topSpendCategory") or "—")
ops_cols[1].metric("Recurring Patterns", ops.get("recurringExpenseCount", 0))
ops_cols[2].metric("Pending Reviews", ops.get("pendingTransfers", 0))

st.subheader("Accounts")
accounts = finance.get("accounts", [])
if accounts:
    st.dataframe(pd.DataFrame(accounts), use_container_width=True, hide_index=True)
else:
    st.info("No accounts yet")

st.subheader("Recent Transactions")
txs = finance.get("recentTransactions", [])
if txs:
    st.dataframe(pd.DataFrame(txs), use_container_width=True, hide_index=True)
else:
    st.info("No transactions yet")
