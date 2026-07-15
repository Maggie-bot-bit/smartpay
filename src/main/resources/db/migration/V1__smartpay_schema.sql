create table app_users (
    id bigserial primary key,
    full_name varchar(255) not null,
    email varchar(255) not null unique,
    password_hash varchar(255) not null,
    role varchar(255) not null,
    created_at timestamp not null
);

create table accounts (
    id bigserial primary key,
    user_id bigint not null references app_users(id),
    name varchar(255) not null,
    type varchar(255) not null,
    status varchar(255) not null,
    balance numeric(19, 2) not null,
    version bigint,
    created_at timestamp not null
);

create table transactions (
    id bigserial primary key,
    user_id bigint not null references app_users(id),
    account_id bigint not null references accounts(id),
    type varchar(255) not null,
    amount numeric(19, 2) not null,
    category varchar(255) not null,
    description varchar(255),
    payment_method varchar(255),
    reference_number varchar(255) unique,
    created_at timestamp not null
);

create table transfers (
    id bigserial primary key,
    sender_id bigint not null references app_users(id),
    recipient_id bigint references app_users(id),
    from_account_id bigint not null references accounts(id),
    to_account_id bigint references accounts(id),
    recipient_email varchar(255) not null,
    amount numeric(19, 2) not null,
    category varchar(255),
    description varchar(255),
    payment_method varchar(255),
    status varchar(255) not null,
    risk_flagged boolean not null,
    idempotency_key varchar(255) not null unique,
    review_note varchar(255),
    created_at timestamp not null
);

create table outbox_events (
    id bigserial primary key,
    event_type varchar(255) not null,
    payload varchar(2000) not null,
    published boolean not null,
    created_at timestamp not null
);

create table payment_links (
    id bigserial primary key,
    code varchar(16) not null unique,
    owner_id bigint not null references app_users(id),
    destination_account_id bigint not null references accounts(id),
    amount numeric(19, 2) not null,
    currency varchar(255) not null,
    description varchar(255) not null,
    status varchar(255) not null,
    created_at timestamp not null
);

create table kyc_profiles (
    id bigserial primary key,
    user_id bigint not null unique references app_users(id),
    pan varchar(255),
    phone varchar(255),
    status varchar(255) not null,
    otp varchar(255),
    updated_at timestamp not null
);

create table budgets (
    id bigserial primary key,
    user_id bigint not null references app_users(id),
    category varchar(255) not null,
    month_value integer not null,
    year_value integer not null,
    limit_amount numeric(19, 2) not null,
    constraint uk_budget_user_category_month unique (user_id, category, month_value, year_value)
);

create index idx_app_users_email on app_users(email);
create index idx_accounts_user on accounts(user_id);
create index idx_accounts_status on accounts(status);
create index idx_tx_user_created on transactions(user_id, created_at);
create index idx_tx_account on transactions(account_id);
create index idx_tx_category on transactions(category);
create index idx_transfer_sender on transfers(sender_id);
create index idx_transfer_status on transfers(status);
create index idx_transfer_idempotency on transfers(idempotency_key);
create index idx_outbox_published on outbox_events(published);
create index idx_payment_links_code on payment_links(code);
create index idx_payment_links_owner on payment_links(owner_id);
create index idx_kyc_user on kyc_profiles(user_id);
