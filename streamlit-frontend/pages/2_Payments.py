import uuid
import streamlit as st
import pandas as pd
from api_client import post, get, patch, ApiError, API_BASE_URL, handle_auth_error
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
    state = {
        "accounts": get("/api/finance/dashboard", _token).get("accounts", []),
        "transfers": get("/api/payments/transfers", _token),
        "payment_links": get("/api/payment-links", _token),
    }
    try:
        state["pending"] = get("/api/payments/transfers/pending", _token)
        state["is_reviewer"] = True
    except ApiError:
        # Non-admin users are not allowed to see the review queue.
        state["pending"] = {"transfers": [], "count": 0}
        state["is_reviewer"] = False
    return state

if st.button("Refresh Payments View", type="primary"):
    load_state.clear()

with st.spinner("Loading payment workspace..."):
    try:
        state = load_state(st.session_state.token)
    except ApiError as e:
        if handle_auth_error(e):
            st.stop()
        st.error(str(e))
        st.stop()

accounts = state["accounts"]
account_options = {f"#{a['id']} • {a['name']} • {a['type']} • {a.get('status', 'ACTIVE')}": a['id'] for a in accounts}
account_labels = list(account_options.keys()) if account_options else ["No accounts available"]

st.subheader("Checkout & Payment Links")
checkout_tab, link_tab, pay_tab = st.tabs(["Razorpay Order", "Create Link", "Pay Link"])

with checkout_tab:
    order_col, verify_col = st.columns(2)
    with order_col:
        with st.form("create_razorpay_order"):
            order_amount = st.number_input("Order amount", min_value=1, step=100, value=49900)
            order_currency = st.selectbox("Currency", ["INR", "USD", "EUR"])
            order_receipt = st.text_input("Receipt", value=f"rcpt_{uuid.uuid4().hex[:8]}")
            if st.form_submit_button("Create Checkout Order", type="primary"):
                try:
                    data = post("/api/payments/create-order", {
                        "amount": int(order_amount),
                        "currency": order_currency,
                        "receipt": order_receipt,
                    })
                    st.success(f"Order created: {data.get('id')}")
                    st.json(data)
                except ApiError as e:
                    st.error(str(e))
    with verify_col:
        with st.form("verify_razorpay_payment"):
            razorpay_order_id = st.text_input("Razorpay Order ID")
            razorpay_payment_id = st.text_input("Razorpay Payment ID")
            razorpay_signature = st.text_input("Razorpay Signature")
            if st.form_submit_button("Verify Payment", type="primary"):
                try:
                    data = post("/api/payments/verify", {
                        "razorpayOrderId": razorpay_order_id,
                        "razorpayPaymentId": razorpay_payment_id,
                        "razorpaySignature": razorpay_signature,
                    })
                    st.success(data.get("message", "Payment verified"))
                    st.json(data)
                except ApiError as e:
                    st.error(str(e))
    st.caption("With demo Razorpay keys, the backend returns mock orders and accepts any non-empty signature.")

with link_tab:
    create_col, list_col = st.columns([1, 1.2])
    with create_col:
        with st.form("create_payment_link"):
            destination_label = st.selectbox("Destination Account", account_labels, key="link_destination")
            link_amount = st.number_input("Link Amount", min_value=0.01, step=1.0, value=499.0, key="link_amount")
            link_currency = st.selectbox("Link Currency", ["INR", "USD", "EUR"], key="link_currency")
            link_description = st.text_input("Link Description", value="SmartPay checkout")
            if st.form_submit_button("Create Payment Link", type="primary", disabled=not account_options):
                try:
                    data = post("/api/payment-links", {
                        "destinationAccountId": int(account_options[destination_label]),
                        "amount": float(link_amount),
                        "currency": link_currency,
                        "description": link_description,
                    }, st.session_state.token)
                    st.success(f"Payment link created: {data.get('code')}")
                    st.code(data.get("url", f"{API_BASE_URL}/p/{data.get('code', '')}"))
                    load_state.clear()
                except ApiError as e:
                    st.error(str(e))
    with list_col:
        links_df = pd.DataFrame(state.get("payment_links", []))
        if not links_df.empty:
            st.dataframe(links_df, use_container_width=True, hide_index=True)
        else:
            st.info("No payment links yet")

with pay_tab:
    with st.form("pay_payment_link"):
        pay_code = st.text_input("Payment Link Code")
        from_label = st.selectbox("Pay From Account", account_labels, key="pay_link_account")
        pay_idem = st.text_input("Payment Idempotency Key", value=str(uuid.uuid4()), key="pay_link_idem")
        if st.form_submit_button("Pay Link", type="primary", disabled=not account_options):
            try:
                code = pay_code.strip().rstrip("/").split("/")[-1]
                data = post(f"/api/payment-links/{code}/pay", {
                    "fromAccountId": int(account_options[from_label]),
                    "idempotencyKey": pay_idem,
                }, st.session_state.token)
                st.success(f"Payment submitted: transfer #{data.get('id')} ({data.get('status')})")
                if data.get("riskFlagged"):
                    st.warning("This payment was flagged and queued for manual review.")
                load_state.clear()
            except ApiError as e:
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))

st.divider()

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
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))

    st.subheader("Update Account Status")
    with st.form("account_status"):
        selected_label = st.selectbox("Account", account_labels)
        status = st.selectbox("New Status", ["ACTIVE", "FROZEN", "CLOSED"])
        if st.form_submit_button("Update Status", type="primary", disabled=not account_options):
            try:
                patch(f"/api/finance/accounts/{account_options[selected_label]}/status", {"status": status}, st.session_state.token)
                st.success("Account status updated")
                load_state.clear()
            except ApiError as e:
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))

with col_b:
    st.subheader("Record Transaction")
    with st.form("add_tx"):
        selected_tx_label = st.selectbox("Account for transaction", account_labels, key="tx_account")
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
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))

st.subheader("User-to-User Transfer")
with st.form("transfer"):
    c1, c2 = st.columns(2)
    with c1:
        transfer_account = st.selectbox("From Account", account_labels, key="transfer_account")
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
            if handle_auth_error(e):
                st.stop()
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
    if handle_auth_error(e):
        st.stop()
    st.error(str(e))

st.subheader("Pending Review Queue")
if not state.get("is_reviewer"):
    st.info("Reviewing and reversing transfers requires an admin login (admin@smartpay.dev / password).")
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
                if handle_auth_error(e):
                    st.stop()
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
            if handle_auth_error(e):
                st.stop()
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
                if handle_auth_error(e):
                    st.stop()
                st.error(str(e))
except ApiError as e:
    if handle_auth_error(e):
        st.stop()
    st.info("Admin/risk panel is available only for admin users.")
