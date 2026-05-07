import streamlit as st


def apply_theme() -> None:
    st.markdown(
        """
        <style>
        .stApp {background: radial-gradient(circle at 10% 20%, #0f172a 0%, #111827 40%, #0b1020 100%); color: #e5e7eb;}
        [data-testid="stHeader"] {background: transparent;}

        /* Sidebar: stronger hover because navigation benefits from it */
        [data-testid="stSidebar"] {
            background: rgba(17, 24, 39, 0.88);
            border-right: 1px solid rgba(148,163,184,.22);
            backdrop-filter: blur(10px);
        }
        [data-testid="stSidebarNav"] {padding-top: .5rem;}
        [data-testid="stSidebarNav"] a {
            border-radius: 12px;
            margin: 4px 8px;
            padding: 10px 12px !important;
            transition: all .22s ease-in-out;
            border: 1px solid transparent;
            background: rgba(30,41,59,.35);
        }
        [data-testid="stSidebarNav"] a:hover {
            background: rgba(51,65,85,.92);
            border: 1px solid rgba(99,102,241,.70);
            transform: translateX(4px);
            box-shadow: 0 10px 22px rgba(30,64,175,.18);
        }
        [data-testid="stSidebarNav"] a span {
            color: #e5e7eb !important;
            font-weight: 500;
        }
        [data-testid="stSidebarNav"] a:hover span {
            color: #ffffff !important;
        }
        [data-testid="stSidebarNav"] a[aria-current="page"] {
            background: linear-gradient(135deg, rgba(79,70,229,.95), rgba(37,99,235,.92));
            border: 1px solid rgba(165,180,252,.65);
            box-shadow: 0 12px 28px rgba(37,99,235,.22);
        }

        .block-container {padding-top: 1.2rem; max-width: 1200px;}

        /* Cards: medium hover because summary panels are focus-worthy */
        .sp-card {
            background: rgba(30,41,59,.65);
            border: 1px solid rgba(148,163,184,.25);
            padding: 14px 16px;
            border-radius: 16px;
            backdrop-filter: blur(8px);
            transition: border-color .2s ease, box-shadow .2s ease, transform .2s ease;
        }
        .sp-card:hover {
            transform: translateY(-2px);
            border-color: rgba(99,102,241,.72);
            box-shadow: 0 10px 24px rgba(30,64,175,.14);
        }
        .sp-title {font-size: 1.05rem; font-weight: 700; margin-bottom: .35rem;}
        .sp-muted {opacity: .82; font-size: .92rem;}

        /* Buttons: light hover, useful because they are actionable */
        button, .stButton > button, button[kind="primary"] {
            border-radius: 10px !important;
            transition: transform .18s ease, box-shadow .18s ease, border-color .18s ease !important;
        }
        .stButton > button:hover, button[kind="primary"]:hover {
            transform: translateY(-1px);
            box-shadow: 0 8px 18px rgba(59,130,246,.20);
        }

        /* Inputs/forms: keep calm, avoid distracting hover */
        .stTextInput input, .stNumberInput input, .stTextArea textarea {
            border-radius: 10px !important;
        }
        .stTextInput input:hover, .stNumberInput input:hover, .stTextArea textarea:hover {
            border-color: rgba(148,163,184,.45) !important;
            box-shadow: none !important;
            transform: none !important;
        }
        div[data-baseweb="select"] > div:hover {
            border-color: rgba(148,163,184,.45) !important;
            box-shadow: none !important;
        }

        /* Data areas: minimal hover so tables/content remain readable */
        [data-testid="stDataFrame"] {
            border-radius: 14px;
            overflow: hidden;
        }
        [data-testid="stDataFrame"]:hover {
            box-shadow: 0 0 0 1px rgba(148,163,184,.10);
        }

        /* Tabs: subtle hover because they are navigational */
        button[role="tab"] {
            transition: background .18s ease, color .18s ease, border-color .18s ease;
            border-radius: 10px !important;
        }
        button[role="tab"]:hover {
            background: rgba(51,65,85,.55) !important;
            border-color: rgba(99,102,241,.35) !important;
        }
        </style>
        """,
        unsafe_allow_html=True,
    )


def top_nav_hint(title: str, subtitle: str = "") -> None:
    st.markdown(f"<div class='sp-card'><div class='sp-title'>{title}</div><div class='sp-muted'>{subtitle}</div></div>", unsafe_allow_html=True)
