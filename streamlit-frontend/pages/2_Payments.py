import uuid
import streamlit as st
import pandas as pd
from api_client import post, get, patch, ApiError
from ui import apply_theme, top_nav_hint

st.set_page_config(page_title="SmartPay Payments", page_icon="💸", layout="wide")
apply_theme()

st.title("💸 Payments & Risk Ops")
top_nav_hint("Reliable money movement", "Transfers, reviews, reversals, account controls, and risk operations")

if not st.session_state.get("token"):
    st.warning("Please login from Home page.")
    st.stop()

@st.cache_data(ttl=15, show_spinner=False)
def load_state(_token: str):
    return {
        "accounts": get("/api/finance/dashboard", _token).get("accounts", []),
        "transfers": get("/api/payments/transfers", _token),
        "pending": get("/api/payments/transfers/pending", _token),
    }

if st.button("Refresh Payments View", type="primary"):
    load_state.clear()

with st.spinner("Loading payment workspace..."):
    try:
        state = load_state(st.session_state.token)
    except ApiError as e:
        st.error(str(e))
        st.stop()

accounts = state["accounts"]
account_options = {f"#{a['id']} • {a['name']} • {a['type']} • {a.get('status', 'ACTIVE')}": a['id'] for a in accounts}

col_a, col_b = st.columns(2)

with col_a:
    st.subheader("Create Account")
    with st.form("create_account"):
        name = st.text_input("Account name")
        acc_type = st.selectbox("Type", ["WALLET", "BANK", "CARD", "SAVINGS"])
        if st.form_submit_button("Add Account", type="primary"):
            try:
                data = post("/api/finance/accounts", {"name": name, "type": acc_type}, st.session_state.token)
                st.success(f"Created account #{data.get('id')}")
                load_state.clear()
            except ApiError as e:
                st.error(str(e))

    st.subheader("Update Account Status")
    with st.form("account_status"):
        selected_label = st.selectbox("Account", list(account_options.keys()) if account_options else ["No accounts available"])
        status = st.selectbox("New Status", ["ACTIVE", "FROZEN", "CLOSED"])
        if st.form_submit_button("Update Status", type="primary", disabled=not account_options):
            try:
                patch(f"/api/finance/accounts/{account_options[selected_label]}/status", {"status": status}, st.session_state.token)
                st.success("Account status updated")
                load_state.clear()
            except ApiError as e:
                st.error(str(e))

with col_b:
    st.subheader("Record Transaction")
    with st.form("add_tx"):
        selected_tx_label = st.selectbox("Account for transaction", list(account_options.keys()) if account_options else ["No accounts available"], key="tx_account")
        tx_type = st.selectbox("Transaction type", ["CREDIT", "DEBIT"])
        amount = st.number_input("Amount", min_value=0.01, step=0.01)
        category = st.text_input("Category", value="GENERAL")
        description = st.text_input("Description")
        payment_method = st.selectbox("Payment Method", ["UPI", "CARD", "NETBANKING", "WALLET"])
        reference_number = st.text_input("Reference Number", value=f"MAN-{uuid.uuid4().hex[:8].upper()}")
        if st.form_submit_button("Save Transaction", type="primary", disabled=not account_options):
            try:
                post("/api/finance/transactions", {
                    "accountId": int(account_options[selected_tx_label]),
                    "type": tx_type,
                    "amount": float(amount),
                    "category": category,
                    "description": description,
                    "paymentMethod": payment_method,
                    "referenceNumber": reference_number,
                }, st.session_state.token)
                st.success("Transaction saved")
                load_state.clear()
            except ApiError as e:
                st.error(str(e))

st.subheader("User-to-User Transfer")
with st.form("transfer"):
    c1, c2 = st.columns(2)
    with c1:
        transfer_account = st.selectbox("From Account", list(account_options.keys()) if account_options else ["No accounts available"], key="transfer_account")
        recipient_email = st.text_input("Recipient Email")
        t_amount = st.number_input("Transfer Amount", min_value=0.01, step=0.01, key="t_amt")
    with c2:
        t_category = st.text_input("Category", value="TRANSFER")
        t_description = st.text_input("Description", value="P2P transfer")
        payment_method = st.selectbox("Transfer Method", ["UPI", "CARD", "NETBANKING", "WALLET"], key="transfer_pm")
        idem = st.text_input("Idempotency Key", value=str(uuid.uuid4()))

    if st.form_submit_button("Send Money", type="primary", disabled=not account_options):
        try:
            data = post("/api/payments/transfer", {
                "fromAccountId": int(account_options[transfer_account]),
                "recipientEmail": recipient_email,
                "amount": float(t_amount),
                "category": t_category,
                "description": t_description,
                "idempotencyKey": idem,
                "paymentMethod": payment_method,
            }, st.session_state.token)
            st.success(f"Transfer created: #{data.get('id')} ({data.get('status')})")
            if data.get("riskFlagged"):
                st.warning("This transfer was flagged and queued for manual review.")
            load_state.clear()
        except ApiError as e:
            st.error(str(e))

st.subheader("Transfer History")
transfer_filters = st.columns(3)
status_filter = transfer_filters[0].selectbox("Status Filter", ["", "PENDING", "SUCCESS", "FAILED", "REVERSED"])
category_filter = transfer_filters[1].text_input("Category Filter")
query_filter = transfer_filters[2].text_input("Search")

try:
    filtered_transfers = get("/api/payments/transfers", st.session_state.token, {
        "status": status_filter,
        "category": category_filter,
        "query": query_filter,
    })
    transfers_df = pd.DataFrame(filtered_transfers.get("transfers", []))
    if not transfers_df.empty:
        st.dataframe(transfers_df, use_container_width=True, hide_index=True)
    else:
        st.info("No transfers found for the selected filters")
except ApiError as e:
    st.error(str(e))

st.subheader("Pending Review Queue")
pending_df = pd.DataFrame(state["pending"].get("transfers", []))
if not pending_df.empty:
    st.dataframe(pending_df, use_container_width=True, hide_index=True)
    with st.form("review_transfer"):
        transfer_id = st.number_input("Pending Transfer ID", min_value=1, step=1)
        approve = st.selectbox("Decision", ["APPROVE", "REJECT"])
        note = st.text_input("Review Note", value="Reviewed in operations panel")
        if st.form_submit_button("Submit Review", type="primary"):
            try:
                post(f"/api/payments/transfers/{int(transfer_id)}/review", {
                    "approve": approve == "APPROVE",
                    "note": note,
                }, st.session_state.token)
                st.success("Review decision submitted")
                load_state.clear()
            except ApiError as e:
                st.error(str(e))
else:
    st.info("No pending transfers currently")

st.subheader("Reverse Successful Transfer")
with st.form("reverse_transfer"):
    reverse_id = st.number_input("Transfer ID to Reverse", min_value=1, step=1)
    reverse_reason = st.text_input("Reason", value="User requested reversal")
    if st.form_submit_button("Reverse Transfer"):
        try:
            post(f"/api/payments/transfers/{int(reverse_id)}/reverse", {"reason": reverse_reason}, st.session_state.token)
            st.success("Transfer reversed")
            load_state.clear()
        except ApiError as e:
            st.error(str(e))

st.subheader("Admin / Risk Panel")
try:
    risk = get("/api/admin/risk/dashboard", st.session_state.token)
    rc1, rc2, rc3 = st.columns(3)
    rc1.metric("Flagged Cases", risk.get("flaggedCount", 0))
    rc2.metric("Pending Reviews", risk.get("pendingCount", 0))
    rc3.metric("Failed Transfers", risk.get("failedCount", 0))

    flagged = pd.DataFrame(risk.get("recentFlaggedTransfers", []))
    if not flagged.empty:
        st.dataframe(flagged, use_container_width=True, hide_index=True)

    with st.form("freeze_from_risk"):
        risk_account_id = st.number_input("Risk Account ID", min_value=1, step=1, key="risk_account_id")
        risk_status = st.selectbox("Risk Action", ["FROZEN", "ACTIVE", "CLOSED"])
        risk_note = st.text_input("Risk Note", value="Updated from risk operations panel")
        if st.form_submit_button("Apply Risk Action", type="primary"):
            try:
                patch(f"/api/admin/risk/accounts/{int(risk_account_id)}/status", {
                    "status": risk_status,
                    "note": risk_note,
                }, st.session_state.token)
                st.success("Risk action applied")
                load_state.clear()
            except ApiError as e:
                st.error(str(e))
except ApiError:
    st.info("Admin/risk panel is available only for admin users.")
