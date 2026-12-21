-- ============================================================================
-- P2-3: Unified Flyway Baseline Schema (PostgreSQL 17.12, post P2-1 / P2-6)
-- Consolidated from legacy migrations (archived in db/migration_legacy/).
-- Includes tables, sequences, indexes, constraints, and essential baseline
-- reference data (roles, notification_settings, sales_channels, bom_categories,
-- packaging_space_rules, dynamic_screen, dynamic_menu, dynamic_menu_permission).
-- Dummy/business data is intentionally excluded.
-- ============================================================================

--
-- PostgreSQL database dump
--


-- Dumped from database version 17.12
-- Dumped by pg_dump version 17.12




--
-- Name: access_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE access_logs (
    id bigint NOT NULL,
    username character varying(255) NOT NULL,
    name character varying(255),
    action character varying(50) NOT NULL,
    page_url character varying(255),
    page_name character varying(255),
    ip_address character varying(100),
    user_agent text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: access_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE access_logs_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: access_logs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: announcement_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE announcement_categories (
    id bigint NOT NULL,
    name character varying(50) NOT NULL,
    color character varying(7) DEFAULT '#475569'::character varying NOT NULL,
    is_bold boolean DEFAULT false,
    sort_order integer DEFAULT 0,
    is_deleted boolean DEFAULT false,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: announcement_categories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE announcement_categories_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: announcement_categories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: announcement_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE announcement_number_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: announcements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE announcements (
    id bigint NOT NULL,
    title character varying(255),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    category_id bigint,
    target_type character varying(30) DEFAULT 'ALL'::character varying,
    email_sent boolean DEFAULT false,
    email_sent_at timestamp without time zone,
    target_category character varying(100),
    target_manufacturer character varying(100),
    target_departments text,
    announcement_number character varying(100),
    content text,
    target_roles text,
    created_by_username character varying(255),
    created_by_name character varying(255),
    is_deleted boolean DEFAULT false,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: announcements_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE announcements_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: announcements_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: approval_doc_types; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE approval_doc_types (
    id bigint NOT NULL,
    code character varying(50) NOT NULL,
    name character varying(100) NOT NULL,
    source_table character varying(100) NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    source_screen character varying(100)
);


--
-- Name: approval_doc_types_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE approval_doc_types_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: approval_doc_types_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: approval_document_reads; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE approval_document_reads (
    id bigint NOT NULL,
    document_id bigint NOT NULL,
    user_id bigint NOT NULL,
    read_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: approval_document_reads_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE approval_document_reads_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: approval_document_reads_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: approval_documents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE approval_documents (
    id bigint NOT NULL,
    doc_type_id bigint NOT NULL,
    source_record_id bigint,
    template_id bigint,
    title character varying(255) NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    submitted_by bigint NOT NULL,
    submitted_at timestamp without time zone,
    completed_at timestamp without time zone,
    parent_document_id bigint,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    content text,
    retention_period character varying(50),
    reference_type character varying(60),
    reference_id bigint
);


--
-- Name: approval_documents_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE approval_documents_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: approval_documents_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: approval_history_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE approval_history_logs (
    id bigint NOT NULL,
    document_id bigint NOT NULL,
    actor_user_id bigint NOT NULL,
    action character varying(30) NOT NULL,
    detail_json text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: approval_history_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE approval_history_logs_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: approval_history_logs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: approval_step_instances; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE approval_step_instances (
    id bigint NOT NULL,
    document_id bigint NOT NULL,
    step_order integer NOT NULL,
    step_type character varying(20) NOT NULL,
    assignee_user_id bigint NOT NULL,
    is_adhoc boolean DEFAULT false NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    comment text,
    processed_at timestamp without time zone,
    read_at timestamp without time zone
);


--
-- Name: approval_step_instances_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE approval_step_instances_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: approval_step_instances_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: approval_template_steps; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE approval_template_steps (
    id bigint NOT NULL,
    template_id bigint NOT NULL,
    step_order integer NOT NULL,
    step_type character varying(20) NOT NULL,
    assignee_type character varying(20) NOT NULL,
    assignee_role character varying(50),
    assignee_department_id bigint,
    assignee_user_id bigint,
    condition_json text,
    is_required boolean DEFAULT true NOT NULL
);


--
-- Name: approval_template_steps_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE approval_template_steps_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: approval_template_steps_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: approval_templates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE approval_templates (
    id bigint NOT NULL,
    doc_type_id bigint NOT NULL,
    version integer DEFAULT 1 NOT NULL,
    is_current boolean DEFAULT true NOT NULL,
    created_by bigint NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: approval_templates_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE approval_templates_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: approval_templates_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: audit_checklists; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE audit_checklists (
    id bigint NOT NULL,
    internal_audit_id bigint NOT NULL,
    clause_number character varying(100) NOT NULL,
    checkpoint text NOT NULL,
    audit_method character varying(100),
    evidence_notes text,
    result character varying(50) DEFAULT 'CONFORMING'::character varying NOT NULL,
    audited_by character varying(100),
    audited_date date,
    remarks text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    created_by character varying(50),
    last_modified_by character varying(50)
);


--
-- Name: audit_checklists_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS audit_checklists_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE audit_checklists ALTER COLUMN id SET DEFAULT nextval('audit_checklists_id_seq');


--
-- Name: audit_findings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE audit_findings (
    id bigint NOT NULL,
    finding_number character varying(50) NOT NULL,
    internal_audit_id bigint NOT NULL,
    audit_checklist_id bigint,
    clause_number character varying(100) NOT NULL,
    classification character varying(50) NOT NULL,
    status character varying(50) DEFAULT 'OPEN'::character varying NOT NULL,
    finding_details text NOT NULL,
    requirement_criteria text,
    auditee_action_plan text,
    action_due_date date,
    action_completed_date date,
    capa_number character varying(50),
    verified_by character varying(100),
    verified_date date,
    verification_notes text,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    created_by character varying(50),
    last_modified_by character varying(50)
);


--
-- Name: audit_findings_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS audit_findings_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE audit_findings ALTER COLUMN id SET DEFAULT nextval('audit_findings_id_seq');


--
-- Name: audit_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE audit_logs (
    id bigint NOT NULL,
    entity_type character varying(255),
    entity_id bigint,
    action character varying(255),
    modifier character varying(255),
    modified_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    description text,
    old_value text,
    new_value text,
    modifier_id bigint,
    modifier_username character varying(50),
    modifier_name character varying(100),
    modifier_company character varying(100),
    change_detail text,
    record_hash character varying(64),
    prev_hash character varying(64)
);


--
-- Name: audit_logs_archive; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE audit_logs_archive (
    id bigint NOT NULL,
    entity_type character varying(255) NOT NULL,
    entity_id bigint NOT NULL,
    action character varying(255) NOT NULL,
    modifier character varying(255) NOT NULL,
    modified_at timestamp without time zone NOT NULL,
    description text,
    old_value text,
    new_value text,
    modifier_id bigint,
    modifier_username character varying(50),
    modifier_name character varying(100),
    modifier_company character varying(100),
    change_detail text,
    record_hash character varying(64)
);


--
-- Name: audit_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE audit_logs_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: audit_logs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: audit_template_groups; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE audit_template_groups (
    id bigint NOT NULL,
    template_id bigint NOT NULL,
    group_name character varying(100) NOT NULL,
    display_order integer DEFAULT 0
);


--
-- Name: audit_template_groups_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS audit_template_groups_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE audit_template_groups ALTER COLUMN id SET DEFAULT nextval('audit_template_groups_id_seq');


--
-- Name: audit_template_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE audit_template_items (
    id bigint NOT NULL,
    group_id bigint NOT NULL,
    item_content text NOT NULL,
    display_order integer DEFAULT 0,
    is_active boolean DEFAULT true,
    is_deleted boolean DEFAULT false,
    deleted_at timestamp without time zone
);


--
-- Name: audit_template_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS audit_template_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE audit_template_items ALTER COLUMN id SET DEFAULT nextval('audit_template_items_id_seq');


--
-- Name: audit_templates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE audit_templates (
    id bigint NOT NULL,
    classification_name character varying(100) NOT NULL,
    is_active boolean DEFAULT true,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    target_category character varying(100),
    is_deleted boolean DEFAULT false,
    deleted_at timestamp without time zone
);


--
-- Name: audit_templates_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS audit_templates_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE audit_templates ALTER COLUMN id SET DEFAULT nextval('audit_templates_id_seq');


--
-- Name: barcode_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE barcode_records (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    barcode_value character varying(255) NOT NULL,
    barcode_type character varying(50) DEFAULT 'GS1_128'::character varying NOT NULL,
    batch_number character varying(100) NOT NULL,
    gtin character varying(50),
    expiration_date_string character varying(20),
    serial_number character varying(100),
    print_count integer DEFAULT 0 NOT NULL,
    status character varying(50) DEFAULT 'ACTIVE'::character varying NOT NULL,
    issued_by character varying(100),
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: barcode_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS barcode_records_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE barcode_records ALTER COLUMN id SET DEFAULT nextval('barcode_records_id_seq');


--
-- Name: bom_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE bom_categories (
    id bigint NOT NULL,
    main_type character varying(255) NOT NULL,
    sub_type character varying(255) NOT NULL,
    active boolean DEFAULT true,
    updated_by character varying(255),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: bom_categories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE bom_categories_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: bom_categories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: brands; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE brands (
    id bigint NOT NULL,
    name character varying(255) NOT NULL,
    type character varying(100) DEFAULT '기타'::character varying,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: brands_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE brands_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: brands_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: bug_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE bug_reports (
    id bigint NOT NULL,
    title character varying(255),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    server_error text,
    updated_at timestamp without time zone,
    error_category character varying(30) DEFAULT 'UNKNOWN'::character varying,
    occurrence_count integer DEFAULT 1,
    description text,
    steps text,
    screen_name character varying(255),
    url text,
    severity character varying(50),
    status character varying(50) DEFAULT 'OPEN'::character varying,
    reporter_username character varying(255),
    reporter_name character varying(255),
    is_read boolean DEFAULT false NOT NULL,
    read_at timestamp without time zone,
    report_type character varying(20) DEFAULT 'BUG'::character varying NOT NULL,
    environment character varying(20) DEFAULT 'PROD'::character varying,
    screenshot_path character varying(500)
);


--
-- Name: bug_reports_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE bug_reports_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: bug_reports_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: calibration_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE calibration_records (
    id bigint NOT NULL,
    calibration_number character varying(50) NOT NULL,
    equipment_id bigint NOT NULL,
    calibration_date date NOT NULL,
    agency_type character varying(40) NOT NULL,
    agency_name character varying(150),
    certificate_number character varying(100),
    certificate_file_url character varying(500),
    result character varying(40) NOT NULL,
    tolerance_standard character varying(255),
    max_deviation character varying(100),
    calibrated_by character varying(100),
    verified_by character varying(100),
    verification_date date,
    impact_assessment_required boolean DEFAULT false,
    impact_assessment_notes text,
    next_calibration_due_date date NOT NULL,
    remarks text,
    is_deleted boolean DEFAULT false,
    created_by character varying(100),
    last_modified_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: calibration_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS calibration_records_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE calibration_records ALTER COLUMN id SET DEFAULT nextval('calibration_records_id_seq');


--
-- Name: capa_action_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE capa_action_items (
    id bigint NOT NULL,
    capa_id bigint NOT NULL,
    action_type character varying(30) NOT NULL,
    title character varying(200) NOT NULL,
    description text NOT NULL,
    assigned_to character varying(100) NOT NULL,
    target_date date NOT NULL,
    completion_date date,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    completion_notes text,
    verification_notes text,
    verified_by character varying(100),
    verified_at timestamp without time zone,
    created_by character varying(100) NOT NULL,
    updated_by character varying(100) NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: capa_action_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS capa_action_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE capa_action_items ALTER COLUMN id SET DEFAULT nextval('capa_action_items_id_seq');


--
-- Name: capa_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE capa_records (
    id bigint NOT NULL,
    capa_number character varying(50) NOT NULL,
    title character varying(200) NOT NULL,
    source_type character varying(50) NOT NULL,
    source_id bigint,
    source_number character varying(50),
    source_description text,
    category character varying(50) NOT NULL,
    risk_level character varying(30) NOT NULL,
    status character varying(30) NOT NULL,
    problem_description text NOT NULL,
    containment_action text,
    containment_date date,
    containment_responsible character varying(100),
    root_cause_analysis text,
    why1 character varying(255),
    why2 character varying(255),
    why3 character varying(255),
    why4 character varying(255),
    why5 character varying(255),
    fishbone_man text,
    fishbone_machine text,
    fishbone_material text,
    fishbone_method text,
    fishbone_measurement text,
    fishbone_environment text,
    item_code character varying(100),
    product_name character varying(200),
    lot_number character varying(100),
    is_lot_unknown boolean DEFAULT false,
    assigned_to character varying(100) NOT NULL,
    target_completion_date date NOT NULL,
    actual_completion_date date,
    effectiveness_criteria text,
    effectiveness_target_date date,
    effectiveness_reviewed_date date,
    effectiveness_reviewed_by character varying(100),
    effectiveness_result character varying(30) DEFAULT 'NOT_EVALUATED'::character varying,
    effectiveness_evidence text,
    follow_up_action_required boolean DEFAULT false,
    closure_comment text,
    closed_by character varying(100),
    closed_date date,
    created_by character varying(100) NOT NULL,
    updated_by character varying(100) NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    version bigint DEFAULT 0
);


--
-- Name: capa_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS capa_records_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE capa_records ALTER COLUMN id SET DEFAULT nextval('capa_records_id_seq');


--
-- Name: change_action_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE change_action_items (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    change_request_id bigint NOT NULL,
    action_order integer DEFAULT 1 NOT NULL,
    action_title character varying(255) NOT NULL,
    action_details text,
    assigned_person character varying(100) NOT NULL,
    assigned_department character varying(100),
    due_date date NOT NULL,
    completion_date date,
    status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    evidence_doc_url character varying(500),
    verification_notes text,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: change_action_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS change_action_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE change_action_items ALTER COLUMN id SET DEFAULT nextval('change_action_items_id_seq');


--
-- Name: change_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE change_requests (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    change_number character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    category character varying(50) DEFAULT 'PRODUCT'::character varying NOT NULL,
    urgency character varying(30) DEFAULT 'STANDARD'::character varying NOT NULL,
    status character varying(50) DEFAULT 'DRAFT'::character varying NOT NULL,
    target_item_name character varying(200),
    item_code character varying(100),
    initiator_name character varying(100) NOT NULL,
    department character varying(100) NOT NULL,
    request_date date NOT NULL,
    target_completion_date date,
    actual_completion_date date,
    change_reason text NOT NULL,
    current_state text NOT NULL,
    proposed_change text NOT NULL,
    regulatory_impact boolean DEFAULT false,
    regulatory_details text,
    quality_safety_impact boolean DEFAULT false,
    quality_details text,
    validation_required boolean DEFAULT false,
    validation_details text,
    risk_assessment_id bigint,
    risk_assessment_code character varying(50),
    dms_document_id bigint,
    dms_document_number character varying(50),
    design_project_id bigint,
    design_project_code character varying(50),
    ccb_review_date date,
    ccb_attendees character varying(255),
    ccb_summary text,
    ccb_decision character varying(30),
    ccb_conditions text,
    effectiveness_required boolean DEFAULT true,
    effectiveness_due_date date,
    effectiveness_eval_date date,
    effectiveness_status character varying(30) DEFAULT 'PENDING'::character varying,
    effectiveness_summary text,
    evaluator_name character varying(100),
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: change_requests_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS change_requests_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE change_requests ALTER COLUMN id SET DEFAULT nextval('change_requests_id_seq');


--
-- Name: channel_note_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE channel_note_categories (
    id bigint NOT NULL,
    category_key character varying(100) NOT NULL,
    category_label character varying(150) NOT NULL,
    display_order integer NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: channel_note_categories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE channel_note_categories_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: channel_note_categories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: channel_special_notes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE channel_special_notes (
    id bigint NOT NULL,
    channel_id bigint NOT NULL,
    category_id bigint NOT NULL,
    note_content text,
    file_url character varying(500),
    file_type character varying(50),
    expiry_option character varying(100),
    custom_expiry_format character varying(200),
    updated_by character varying(255),
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: channel_special_notes_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE channel_special_notes_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: channel_special_notes_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: channel_sticker_images; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE channel_sticker_images (
    id bigint NOT NULL,
    channel character varying(100),
    image_path character varying(500),
    uploaded_by character varying(100),
    uploaded_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    channel_id bigint
);


--
-- Name: channel_sticker_images_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE channel_sticker_images_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: channel_sticker_images_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: claim_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE claim_history (
    id bigint NOT NULL,
    claim_id bigint,
    old_value text,
    new_value text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    modifier_id bigint,
    modifier_username character varying(50),
    modifier_name character varying(100),
    modifier_company character varying(100),
    modifier character varying(255),
    field_name character varying(255),
    modified_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: claim_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE claim_history_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: claim_history_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: claim_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE claim_number_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: claim_photos; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE claim_photos (
    id bigint NOT NULL,
    claim_id bigint,
    file_path character varying(500),
    file_name character varying(255),
    photo_url character varying(500),
    uploaded_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: claim_photos_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE claim_photos_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: claim_photos_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: claims; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE claims (
    id bigint NOT NULL,
    receipt_date date,
    manufacturer character varying(255),
    claim_content text,
    root_cause_analysis text,
    preventative_action text,
    mfr_root_cause_analysis text,
    mfr_preventative_action text,
    quality_remarks text,
    mfr_remarks text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    claim_number character varying(255),
    is_deleted boolean DEFAULT false,
    shared_with_manufacturer boolean DEFAULT false,
    quality_status character varying(255) DEFAULT '접수대기'::character varying,
    mfr_status character varying(255) DEFAULT '접수대기'::character varying,
    lot_number character varying(255),
    product_name character varying(255),
    item_code character varying(255),
    email_sent_at timestamp without time zone,
    is_critical_claim boolean DEFAULT false,
    critical_request_status character varying(50) DEFAULT 'PENDING'::character varying,
    deleted_at timestamp without time zone,
    country character varying(255),
    occurrence_qty integer,
    primary_category character varying(255),
    secondary_category character varying(255),
    tertiary_category character varying(255),
    quality_check_needed character varying(255),
    consumer_reply_needed character varying(255),
    product_retrieval_needed character varying(255),
    expected_retrieval_date date,
    recall_date date,
    termination_date date,
    quality_received_returned_product character varying(255),
    quality_received_date date,
    manufacturer_response_pdf character varying(255),
    mfr_recall_status character varying(255),
    mfr_recall_date date,
    mfr_termination_date date,
    updated_at timestamp without time zone,
    version bigint,
    is_lot_unknown boolean DEFAULT false,
    complaint_category character varying(50),
    product_type character varying(50),
    safety_eval_required boolean DEFAULT false,
    safety_evaluation_id bigint
);


--
-- Name: claims_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE claims_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: claims_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: coa_request_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE coa_request_logs (
    id bigint NOT NULL,
    inbound_id bigint,
    grn_number character varying(100),
    item_code character varying(100),
    product_name character varying(255),
    lot_number character varying(100),
    manufacturer character varying(255),
    recipient_email character varying(255),
    requested_at timestamp without time zone NOT NULL,
    requested_by character varying(100),
    status character varying(50) DEFAULT 'REQUESTED'::character varying,
    reminder_count integer DEFAULT 0,
    last_reminded_at timestamp without time zone,
    fulfilled_at timestamp without time zone,
    lead_time_hours double precision,
    is_deleted boolean DEFAULT false
);


--
-- Name: coa_request_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE coa_request_logs_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: coa_request_logs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: complaint_action_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE complaint_action_items (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    evaluation_id bigint NOT NULL,
    action_item_number character varying(50) NOT NULL,
    action_type character varying(50) DEFAULT 'CUSTOMER_FEEDBACK'::character varying NOT NULL,
    title character varying(255) NOT NULL,
    description text NOT NULL,
    assignee_name character varying(100) NOT NULL,
    assignee_dept character varying(100),
    due_date date NOT NULL,
    completed_date date,
    status character varying(50) DEFAULT 'PENDING'::character varying NOT NULL,
    action_result text,
    verified_by character varying(100),
    verified_at timestamp without time zone,
    verification_result character varying(50) DEFAULT 'PENDING'::character varying,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: complaint_action_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS complaint_action_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE complaint_action_items ALTER COLUMN id SET DEFAULT nextval('complaint_action_items_id_seq');


--
-- Name: complaint_safety_evaluations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE complaint_safety_evaluations (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    evaluation_number character varying(50) NOT NULL,
    claim_id bigint,
    claim_number character varying(50),
    title character varying(255) NOT NULL,
    product_type character varying(50) DEFAULT 'COSMETIC'::character varying NOT NULL,
    item_code character varying(100) NOT NULL,
    product_name character varying(255) NOT NULL,
    lot_number character varying(100),
    is_lot_unknown boolean DEFAULT false NOT NULL,
    manufacturer character varying(150),
    receipt_date date NOT NULL,
    evaluator_name character varying(100) NOT NULL,
    evaluation_date date NOT NULL,
    customer_name character varying(100),
    customer_contact character varying(100),
    patient_age integer,
    patient_gender character varying(20) DEFAULT 'UNKNOWN'::character varying,
    adverse_event_category character varying(100) NOT NULL,
    symptom_description text NOT NULL,
    onset_days integer DEFAULT 0,
    medical_treatment_given boolean DEFAULT false NOT NULL,
    treatment_details text,
    is_serious boolean DEFAULT false NOT NULL,
    serious_reason character varying(255),
    causality_grade character varying(50) DEFAULT 'EVALUATING'::character varying NOT NULL,
    causality_rationale text,
    reportability_status character varying(50) DEFAULT 'NOT_REPORTABLE'::character varying NOT NULL,
    report_deadline date,
    authority_report_date date,
    authority_report_number character varying(100),
    authority_feedback text,
    investigation_required boolean DEFAULT true NOT NULL,
    no_investigation_reason text,
    investigation_summary text,
    capa_required boolean DEFAULT false NOT NULL,
    capa_status character varying(50) DEFAULT 'NOT_REQUIRED'::character varying NOT NULL,
    capa_number character varying(50),
    capa_rationale text,
    evaluation_status character varying(50) DEFAULT 'SUBMITTED'::character varying NOT NULL,
    closed_by character varying(100),
    closed_at timestamp without time zone,
    closure_remarks text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: complaint_safety_evaluations_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS complaint_safety_evaluations_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE complaint_safety_evaluations ALTER COLUMN id SET DEFAULT nextval('complaint_safety_evaluations_id_seq');


--
-- Name: controlled_documents; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE controlled_documents (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    doc_no character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    doc_type character varying(30) NOT NULL,
    target_family character varying(30) DEFAULT 'COMMON'::character varying NOT NULL,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    revision_no character varying(20) DEFAULT 'Rev. 0'::character varying NOT NULL,
    revision_int integer DEFAULT 0 NOT NULL,
    parent_document_id bigint,
    change_rationale text,
    effective_date date,
    expiration_date date,
    department character varying(100),
    author_name character varying(100),
    reviewer_name character varying(100),
    approver_name character varying(100),
    content text,
    attachment_url character varying(500),
    attachment_file_name character varying(255),
    attachment_file_size bigint,
    approval_doc_id bigint,
    is_deleted boolean DEFAULT false,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: controlled_documents_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS controlled_documents_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE controlled_documents ALTER COLUMN id SET DEFAULT nextval('controlled_documents_id_seq');


--
-- Name: csv_defect_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE csv_defect_records (
    id bigint NOT NULL,
    project_id bigint NOT NULL,
    defect_number character varying(50) NOT NULL,
    defect_title character varying(255) NOT NULL,
    severity character varying(30) NOT NULL,
    test_protocol_number character varying(50),
    description text NOT NULL,
    root_cause text,
    corrective_action text,
    status character varying(30) DEFAULT 'OPEN'::character varying NOT NULL,
    reported_by character varying(100) NOT NULL,
    reported_at timestamp without time zone NOT NULL,
    resolved_by character varying(100),
    resolved_at timestamp without time zone,
    risk_acceptance_justification text,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: csv_defect_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS csv_defect_records_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE csv_defect_records ALTER COLUMN id SET DEFAULT nextval('csv_defect_records_id_seq');


--
-- Name: csv_go_live_approvals; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE csv_go_live_approvals (
    id bigint NOT NULL,
    project_id bigint NOT NULL,
    release_version character varying(50) NOT NULL,
    approval_title character varying(255) NOT NULL,
    system_owner_name character varying(100) NOT NULL,
    system_owner_signed_at timestamp without time zone,
    system_owner_signature_number character varying(50),
    qa_lead_name character varying(100) NOT NULL,
    qa_lead_signed_at timestamp without time zone,
    qa_lead_signature_number character varying(50),
    executive_name character varying(100) NOT NULL,
    executive_signed_at timestamp without time zone,
    executive_signature_number character varying(50),
    final_approval_status character varying(30) DEFAULT 'APPROVED'::character varying NOT NULL,
    go_live_date date NOT NULL,
    contingency_plan text,
    authorized_notes text,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: csv_go_live_approvals_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS csv_go_live_approvals_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE csv_go_live_approvals ALTER COLUMN id SET DEFAULT nextval('csv_go_live_approvals_id_seq');


--
-- Name: csv_test_protocols; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE csv_test_protocols (
    id bigint NOT NULL,
    project_id bigint NOT NULL,
    protocol_number character varying(50) NOT NULL,
    test_phase character varying(20) NOT NULL,
    test_title character varying(255) NOT NULL,
    requirement_mapping character varying(200),
    preconditions text,
    execution_steps text,
    expected_result text,
    actual_result text,
    result_status character varying(30) DEFAULT 'PENDING'::character varying NOT NULL,
    executed_by character varying(100),
    executed_at timestamp without time zone,
    verified_by character varying(100),
    verified_at timestamp without time zone,
    deviation_notes text,
    display_order integer DEFAULT 1 NOT NULL,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: csv_test_protocols_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS csv_test_protocols_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE csv_test_protocols ALTER COLUMN id SET DEFAULT nextval('csv_test_protocols_id_seq');


--
-- Name: csv_validation_projects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE csv_validation_projects (
    id bigint NOT NULL,
    project_code character varying(50) NOT NULL,
    project_name character varying(200) NOT NULL,
    system_version character varying(50) NOT NULL,
    gamp_category character varying(50) NOT NULL,
    system_description text,
    validation_lead character varying(100) NOT NULL,
    qa_manager character varying(100) NOT NULL,
    executive_sponsor character varying(100),
    planned_start_date date,
    planned_end_date date,
    actual_completion_date date,
    project_status character varying(50) NOT NULL,
    overall_conclusion text,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: csv_validation_projects_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS csv_validation_projects_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE csv_validation_projects ALTER COLUMN id SET DEFAULT nextval('csv_validation_projects_id_seq');


--
-- Name: custom_document_types; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE custom_document_types (
    id bigint NOT NULL,
    name character varying(255) NOT NULL,
    period_months integer NOT NULL,
    recurrence_type character varying(50) NOT NULL,
    scope character varying(50) NOT NULL,
    is_active boolean DEFAULT true NOT NULL
);


--
-- Name: custom_document_types_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE custom_document_types_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: custom_document_types_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: dashboard_layouts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE dashboard_layouts (
    id bigint NOT NULL,
    name character varying(100) NOT NULL,
    widget_config text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: dashboard_layouts_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE dashboard_layouts_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: dashboard_layouts_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: dashboard_widget; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE dashboard_widget (
    id bigint NOT NULL,
    dashboard_id bigint NOT NULL,
    widget_id bigint NOT NULL,
    bound_field_key character varying(50) NOT NULL,
    secondary_field_key character varying(50),
    title character varying(100),
    position_x integer DEFAULT 0,
    position_y integer DEFAULT 0,
    width integer DEFAULT 4,
    height integer DEFAULT 3
);


--
-- Name: dashboard_widget_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE dashboard_widget_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: dashboard_widget_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: department_roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE department_roles (
    id bigint NOT NULL,
    department_id bigint NOT NULL,
    role_code character varying(30) NOT NULL,
    user_id bigint NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    started_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    ended_at timestamp without time zone,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: department_roles_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE department_roles_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: department_roles_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: departments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE departments (
    id bigint NOT NULL,
    company_name character varying(100) NOT NULL,
    code character varying(50) NOT NULL,
    name character varying(100) NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    display_order integer DEFAULT 0 NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: departments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE departments_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: departments_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: design_control_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE design_control_items (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    project_id bigint NOT NULL,
    item_code character varying(50) NOT NULL,
    item_type character varying(30) DEFAULT 'DESIGN_INPUT'::character varying NOT NULL,
    title character varying(255) NOT NULL,
    specification text NOT NULL,
    acceptance_criteria text,
    verification_method character varying(255),
    verification_result character varying(30) DEFAULT 'PENDING'::character varying,
    result_summary text,
    evidence_doc_url character varying(500),
    parent_input_item_code character varying(50),
    risk_hazard_code character varying(50),
    responsible_person character varying(100) NOT NULL,
    status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: design_control_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS design_control_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE design_control_items ALTER COLUMN id SET DEFAULT nextval('design_control_items_id_seq');


--
-- Name: design_projects; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE design_projects (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    project_code character varying(50) NOT NULL,
    project_name character varying(200) NOT NULL,
    medical_device_id bigint,
    target_device_name character varying(200) NOT NULL,
    device_classification character varying(30) DEFAULT 'CLASS_II'::character varying NOT NULL,
    project_leader character varying(100) NOT NULL,
    department character varying(100) NOT NULL,
    start_date date NOT NULL,
    target_completion_date date NOT NULL,
    actual_completion_date date,
    current_phase character varying(30) DEFAULT 'PLANNING'::character varying NOT NULL,
    status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    dhf_number character varying(50) NOT NULL,
    dhf_status character varying(30) DEFAULT 'OPEN'::character varying NOT NULL,
    risk_assessment_id bigint,
    description text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: design_projects_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS design_projects_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE design_projects ALTER COLUMN id SET DEFAULT nextval('design_projects_id_seq');


--
-- Name: design_review_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE design_review_records (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    project_id bigint NOT NULL,
    review_number character varying(50) NOT NULL,
    review_phase character varying(30) DEFAULT 'PLANNING'::character varying NOT NULL,
    review_title character varying(200) NOT NULL,
    review_date date NOT NULL,
    attendees character varying(500) NOT NULL,
    review_summary text NOT NULL,
    action_items text,
    gate_decision character varying(30) DEFAULT 'GO'::character varying NOT NULL,
    approval_document_id bigint,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: design_review_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS design_review_records_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE design_review_records ALTER COLUMN id SET DEFAULT nextval('design_review_records_id_seq');


--
-- Name: document_request_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE document_request_logs (
    id bigint NOT NULL,
    requirement_id bigint NOT NULL,
    requested_at timestamp without time zone NOT NULL,
    upload_token character varying(255) NOT NULL,
    token_expires_at timestamp without time zone NOT NULL,
    uploaded_at timestamp without time zone,
    uploaded_file_url character varying(1000),
    email_sent_to character varying(255) NOT NULL,
    reminder_count integer DEFAULT 0 NOT NULL
);


--
-- Name: document_request_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE document_request_logs_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: document_request_logs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: document_requirement_histories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE document_requirement_histories (
    id bigint NOT NULL,
    requirement_id bigint NOT NULL,
    file_name character varying(255),
    file_url character varying(1000),
    uploaded_by character varying(255),
    uploaded_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    change_reason character varying(255),
    status character varying(50)
);


--
-- Name: document_requirement_histories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE document_requirement_histories_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: document_requirement_histories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: document_requirements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE document_requirements (
    id bigint NOT NULL,
    product_id bigint,
    manufacturer_id bigint,
    document_enum_type character varying(100),
    custom_document_type_id bigint,
    last_received_date date,
    next_due_date date,
    status character varying(50) NOT NULL,
    security_token character varying(255),
    token_expires_at timestamp without time zone,
    last_uploaded_by character varying(255),
    last_uploaded_at timestamp without time zone,
    CONSTRAINT chk_requirement_scope CHECK ((((product_id IS NOT NULL) AND (manufacturer_id IS NULL)) OR ((product_id IS NULL) AND (manufacturer_id IS NOT NULL))))
);


--
-- Name: document_requirements_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE document_requirements_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: document_requirements_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: dynamic_attachment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE dynamic_attachment (
    id bigint NOT NULL,
    screen_id bigint NOT NULL,
    record_id bigint NOT NULL,
    field_key character varying(50) NOT NULL,
    stored_file_path character varying(500) NOT NULL,
    file_type character varying(20) DEFAULT 'FILE'::character varying,
    uploaded_by bigint,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: dynamic_attachment_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE dynamic_attachment_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: dynamic_attachment_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: dynamic_dashboard; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE dynamic_dashboard (
    id bigint NOT NULL,
    source_screen_id bigint,
    dashboard_name character varying(100) NOT NULL,
    created_by bigint,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: dynamic_dashboard_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE dynamic_dashboard_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: dynamic_dashboard_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: dynamic_menu; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE dynamic_menu (
    id bigint NOT NULL,
    parent_id bigint,
    menu_name character varying(100) NOT NULL,
    menu_code character varying(50) NOT NULL,
    menu_order integer DEFAULT 0,
    screen_id bigint,
    icon character varying(50),
    is_active boolean DEFAULT true,
    menu_type character varying(20) DEFAULT 'DYNAMIC'::character varying
);


--
-- Name: dynamic_menu_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE dynamic_menu_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: dynamic_menu_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: dynamic_menu_permission; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE dynamic_menu_permission (
    id bigint NOT NULL,
    menu_id bigint NOT NULL,
    role_id bigint NOT NULL,
    can_view boolean DEFAULT true,
    can_create boolean DEFAULT false,
    can_edit boolean DEFAULT false,
    can_delete boolean DEFAULT false
);


--
-- Name: dynamic_menu_permission_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE dynamic_menu_permission_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: dynamic_menu_permission_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: dynamic_screen; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE dynamic_screen (
    id bigint NOT NULL,
    screen_code character varying(50) NOT NULL,
    screen_name character varying(100) NOT NULL,
    screen_type character varying(20) DEFAULT 'GRID'::character varying,
    api_endpoint character varying(200),
    target_table character varying(100),
    description text,
    enable_row_selection boolean DEFAULT false,
    row_selection_mode character varying(10) DEFAULT 'MULTI'::character varying,
    is_active boolean DEFAULT true,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: dynamic_screen_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE dynamic_screen_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: dynamic_screen_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: electronic_signatures; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE electronic_signatures (
    id bigint NOT NULL,
    signature_number character varying(50) NOT NULL,
    document_type character varying(50) NOT NULL,
    target_id bigint NOT NULL,
    target_number character varying(100),
    target_title character varying(300),
    signer_username character varying(100) NOT NULL,
    signer_full_name character varying(100) NOT NULL,
    signer_department character varying(100),
    signer_role character varying(100),
    signature_meaning character varying(50) NOT NULL,
    signature_reason character varying(500),
    signed_at timestamp without time zone NOT NULL,
    ip_address character varying(100),
    user_agent character varying(500),
    reauth_method character varying(50) NOT NULL,
    signature_hash character varying(64) NOT NULL,
    manifest_json text,
    is_revoked boolean DEFAULT false NOT NULL,
    revoked_at timestamp without time zone,
    revoked_by character varying(100),
    revocation_reason character varying(500),
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    content_hash character varying(64),
    requires_resign boolean DEFAULT false NOT NULL
);


--
-- Name: electronic_signatures_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS electronic_signatures_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE electronic_signatures ALTER COLUMN id SET DEFAULT nextval('electronic_signatures_id_seq');


--
-- Name: environmental_monitorings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE environmental_monitorings (
    id bigint NOT NULL,
    monitoring_number character varying(50) NOT NULL,
    area character varying(50) NOT NULL,
    monitoring_date timestamp without time zone NOT NULL,
    temperature numeric(5,2),
    humidity numeric(5,2),
    differential_pressure numeric(6,2),
    airborne_particles_05 integer,
    airborne_particles_50 integer,
    microbial_count integer,
    status character varying(40) DEFAULT 'NORMAL'::character varying NOT NULL,
    inspector character varying(100) NOT NULL,
    corrective_action text,
    remarks text,
    is_deleted boolean DEFAULT false,
    created_by character varying(100),
    last_modified_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: environmental_monitorings_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS environmental_monitorings_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE environmental_monitorings ALTER COLUMN id SET DEFAULT nextval('environmental_monitorings_id_seq');


--
-- Name: equipments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE equipments (
    id bigint NOT NULL,
    equipment_code character varying(50) NOT NULL,
    equipment_name character varying(200) NOT NULL,
    category character varying(50) NOT NULL,
    model_number character varying(100),
    serial_number character varying(100),
    manufacturer character varying(150),
    supplier character varying(150),
    installation_date date,
    installation_location character varying(150),
    department character varying(100),
    manager_name character varying(100),
    status character varying(50) DEFAULT 'OPERATIONAL'::character varying NOT NULL,
    calibration_cycle_months integer DEFAULT 12,
    last_calibration_date date,
    next_calibration_due_date date,
    pm_cycle_months integer DEFAULT 6,
    last_pm_date date,
    next_pm_due_date date,
    criticality character varying(30) DEFAULT 'MEDIUM'::character varying NOT NULL,
    specifications text,
    remarks text,
    is_deleted boolean DEFAULT false,
    created_by character varying(100),
    last_modified_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: equipments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS equipments_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE equipments ALTER COLUMN id SET DEFAULT nextval('equipments_id_seq');


--
-- Name: external_integration_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE external_integration_logs (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    log_number character varying(100) NOT NULL,
    system_type character varying(50) DEFAULT 'ERP'::character varying NOT NULL,
    interface_type character varying(50) DEFAULT 'INVENTORY_RECONCILIATION'::character varying NOT NULL,
    transfer_protocol character varying(50) DEFAULT 'REST_API'::character varying NOT NULL,
    status character varying(50) DEFAULT 'PENDING'::character varying NOT NULL,
    target_batch_number character varying(100),
    request_payload text,
    response_payload text,
    record_count integer DEFAULT 1,
    discrepancy_count integer DEFAULT 0,
    reconciled_by character varying(100),
    reconciliation_notes text,
    reconciled_at timestamp without time zone,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: external_integration_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS external_integration_logs_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE external_integration_logs ALTER COLUMN id SET DEFAULT nextval('external_integration_logs_id_seq');


--
-- Name: ingredient_limit_details; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE ingredient_limit_details (
    id bigint NOT NULL,
    ingredient_id bigint NOT NULL,
    country character varying(10) NOT NULL,
    product_type character varying(100),
    limit_percent double precision,
    condition_text text,
    is_manual boolean DEFAULT false,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: ingredient_limit_details_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE ingredient_limit_details_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: ingredient_limit_details_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: ingredient_precaution_rules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE ingredient_precaution_rules (
    id bigint NOT NULL,
    ingredient_name_kr character varying(500) NOT NULL,
    ingredient_name_en character varying(500),
    cas_number character varying(100),
    operator character varying(20) DEFAULT 'GTE'::character varying NOT NULL,
    threshold_percent double precision,
    threshold_ppm double precision,
    product_category character varying(100) DEFAULT 'ALL'::character varying,
    precaution_type character varying(100) NOT NULL,
    precaution_title character varying(500) NOT NULL,
    precaution_content text NOT NULL,
    regulation_source character varying(500),
    is_active boolean DEFAULT true,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: ingredient_precaution_rules_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE ingredient_precaution_rules_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: ingredient_precaution_rules_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: ingredient_regulation_histories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE ingredient_regulation_histories (
    id bigint NOT NULL,
    inci_name character varying(1000),
    korean_name character varying(2000),
    cas_number character varying(255),
    change_type character varying(50),
    country character varying(50),
    field_name character varying(100),
    old_value character varying(2000),
    new_value character varying(2000),
    updated_by character varying(100),
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: ingredient_regulation_histories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE ingredient_regulation_histories_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: ingredient_regulation_histories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: internal_audits; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE internal_audits (
    id bigint NOT NULL,
    audit_number character varying(50) NOT NULL,
    title character varying(200) NOT NULL,
    audit_type character varying(50) NOT NULL,
    audit_scope character varying(50) NOT NULL,
    criteria character varying(300),
    planned_start_date date NOT NULL,
    planned_end_date date NOT NULL,
    actual_start_date date,
    actual_end_date date,
    auditee_department character varying(100) NOT NULL,
    auditee_lead_name character varying(100) NOT NULL,
    lead_auditor_name character varying(100) NOT NULL,
    lead_auditor_department character varying(100) NOT NULL,
    audit_team_members character varying(300),
    status character varying(50) DEFAULT 'PLANNED'::character varying NOT NULL,
    summary_conclusion text,
    approved_by character varying(100),
    approved_date date,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    created_by character varying(50),
    last_modified_by character varying(50)
);


--
-- Name: internal_audits_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS internal_audits_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE internal_audits ALTER COLUMN id SET DEFAULT nextval('internal_audits_id_seq');


--
-- Name: mail_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE mail_categories (
    id bigint NOT NULL,
    category_code character varying(100) NOT NULL,
    category_name character varying(255) NOT NULL,
    available_variables text,
    deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: mail_categories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE mail_categories_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: mail_categories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: mail_dispatch_histories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE mail_dispatch_histories (
    id bigint NOT NULL,
    domain character varying(50) NOT NULL,
    source_id bigint NOT NULL,
    source_number character varying(100),
    template_code character varying(100),
    template_name character varying(255),
    manufacturer character varying(255),
    recipient_email character varying(500) NOT NULL,
    subject character varying(500) NOT NULL,
    body text,
    sent_by character varying(100),
    sent_at timestamp without time zone NOT NULL,
    dispatch_type character varying(50) DEFAULT 'MANUAL'::character varying,
    reminder_count integer DEFAULT 0,
    status character varying(50) DEFAULT 'PENDING'::character varying,
    replied_at timestamp without time zone,
    lead_time_hours double precision,
    reply_remarks text,
    is_deleted boolean DEFAULT false,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: mail_dispatch_histories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE mail_dispatch_histories_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: mail_dispatch_histories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: mail_templates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE mail_templates (
    id bigint NOT NULL,
    template_code character varying(100) NOT NULL,
    template_name character varying(255) NOT NULL,
    subject character varying(255) NOT NULL,
    body text NOT NULL,
    category character varying(255) NOT NULL,
    active boolean DEFAULT true NOT NULL,
    deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    max_history_count integer DEFAULT 20,
    auto_reminder_enabled boolean DEFAULT false,
    reminder_interval_days integer DEFAULT 3,
    max_reminder_count integer DEFAULT 2,
    reminder_template_code character varying(100)
);


--
-- Name: mail_templates_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE mail_templates_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: mail_templates_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: maintenance_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE maintenance_records (
    id bigint NOT NULL,
    maintenance_number character varying(50) NOT NULL,
    equipment_id bigint NOT NULL,
    maintenance_type character varying(40) NOT NULL,
    maintenance_date date NOT NULL,
    performer character varying(150) NOT NULL,
    cost numeric(12,2) DEFAULT 0,
    maintenance_result character varying(40) NOT NULL,
    parts_replaced character varying(500),
    downtime_hours numeric(6,2) DEFAULT 0,
    details text NOT NULL,
    verified_by character varying(100),
    next_pm_due_date date,
    remarks text,
    is_deleted boolean DEFAULT false,
    created_by character varying(100),
    last_modified_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: maintenance_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS maintenance_records_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE maintenance_records ALTER COLUMN id SET DEFAULT nextval('maintenance_records_id_seq');


--
-- Name: management_reviews; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE management_reviews (
    id bigint NOT NULL,
    review_number character varying(50) NOT NULL,
    title character varying(200) NOT NULL,
    review_type character varying(50) NOT NULL,
    review_date date NOT NULL,
    chairperson_name character varying(100) NOT NULL,
    attendees character varying(500) NOT NULL,
    status character varying(50) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    audit_results_summary text,
    customer_feedback_summary text,
    process_performance_summary text,
    capa_status_summary text,
    previous_follow_up_summary text,
    regulatory_changes_summary text,
    recommendations_summary text,
    qms_improvement_decisions text,
    product_improvement_decisions text,
    resource_allocation_decisions text,
    next_review_due_date date,
    approved_by character varying(100),
    approved_date date,
    minutes_file_url character varying(500),
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    created_by character varying(50),
    last_modified_by character varying(50)
);


--
-- Name: management_reviews_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS management_reviews_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE management_reviews ALTER COLUMN id SET DEFAULT nextval('management_reviews_id_seq');


--
-- Name: manufacturer_audit_group_results; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_audit_group_results (
    id bigint NOT NULL,
    audit_id bigint NOT NULL,
    group_id bigint NOT NULL,
    feedback text
);


--
-- Name: manufacturer_audit_group_results_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS manufacturer_audit_group_results_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE manufacturer_audit_group_results ALTER COLUMN id SET DEFAULT nextval('manufacturer_audit_group_results_id_seq');


--
-- Name: manufacturer_audit_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_audit_history (
    id bigint NOT NULL,
    audit_id bigint NOT NULL,
    modifier character varying(255) NOT NULL,
    modifier_id bigint,
    modifier_username character varying(255),
    modifier_name character varying(255),
    modifier_company character varying(255),
    modified_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    field_name character varying(255),
    old_value text,
    new_value text
);


--
-- Name: manufacturer_audit_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS manufacturer_audit_history_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE manufacturer_audit_history ALTER COLUMN id SET DEFAULT nextval('manufacturer_audit_history_id_seq');


--
-- Name: manufacturer_audit_negative_photos; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_audit_negative_photos (
    audit_id bigint NOT NULL,
    photo_url character varying(255) NOT NULL
);


--
-- Name: manufacturer_audit_positive_photos; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_audit_positive_photos (
    audit_id bigint NOT NULL,
    photo_url character varying(255) NOT NULL
);


--
-- Name: manufacturer_audit_results; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_audit_results (
    id bigint NOT NULL,
    audit_id bigint NOT NULL,
    item_id bigint NOT NULL,
    score integer,
    remarks text,
    CONSTRAINT manufacturer_audit_results_score_check CHECK (((score >= 1) AND (score <= 5)))
);


--
-- Name: manufacturer_audit_results_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS manufacturer_audit_results_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE manufacturer_audit_results ALTER COLUMN id SET DEFAULT nextval('manufacturer_audit_results_id_seq');


--
-- Name: manufacturer_audits; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_audits (
    id bigint NOT NULL,
    audit_date date NOT NULL,
    manufacturer_id bigint NOT NULL,
    template_id bigint NOT NULL,
    audit_type character varying(50) NOT NULL,
    total_score integer DEFAULT 0,
    grade character varying(5) DEFAULT 'F'::character varying,
    final_evaluation text,
    report_file_url character varying(255),
    modifier_info character varying(255),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    positive_feedback text,
    negative_feedback text,
    auditor character varying(255),
    is_deleted boolean DEFAULT false,
    deleted_at timestamp without time zone
);


--
-- Name: manufacturer_audits_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS manufacturer_audits_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE manufacturer_audits ALTER COLUMN id SET DEFAULT nextval('manufacturer_audits_id_seq');


--
-- Name: manufacturer_categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_categories (
    id bigint NOT NULL,
    name character varying(255) NOT NULL,
    is_active boolean DEFAULT true,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: manufacturer_categories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE manufacturer_categories_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: manufacturer_categories_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: manufacturer_files; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_files (
    id bigint NOT NULL,
    manufacturer_id bigint,
    file_path character varying(500),
    file_name character varying(255),
    category character varying(100)
);


--
-- Name: manufacturer_files_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE manufacturer_files_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: manufacturer_files_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: manufacturer_invite_tokens; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturer_invite_tokens (
    id bigint NOT NULL,
    manufacturer_id bigint NOT NULL,
    token character varying(100) NOT NULL,
    created_by character varying(100),
    expires_at timestamp without time zone NOT NULL,
    used_at timestamp without time zone,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: manufacturer_invite_tokens_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE manufacturer_invite_tokens_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: manufacturer_invite_tokens_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: manufacturers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE manufacturers (
    id bigint NOT NULL,
    name character varying(255),
    identification_code character varying(255),
    manufacturer_code character varying(255),
    category character varying(255),
    contact_person character varying(255),
    phone_number character varying(255),
    email character varying(255),
    homepage character varying(255),
    description text,
    active boolean DEFAULT true,
    is_deleted boolean DEFAULT false,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    department character varying(255),
    "position" character varying(255)
);


--
-- Name: manufacturers_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE manufacturers_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: manufacturers_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: master_data_source; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE master_data_source (
    id bigint NOT NULL,
    source_key character varying(50) NOT NULL,
    source_table character varying(100) NOT NULL,
    value_field character varying(50) NOT NULL,
    display_field character varying(50) NOT NULL,
    search_api_endpoint character varying(200) NOT NULL,
    description character varying(200)
);


--
-- Name: master_data_source_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE master_data_source_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: master_data_source_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: master_packaging_material_layers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE master_packaging_material_layers (
    id bigint NOT NULL,
    layer_seq integer NOT NULL,
    material_name character varying(255) NOT NULL,
    weight double precision NOT NULL,
    thickness double precision NOT NULL,
    master_material_id bigint
);


--
-- Name: master_packaging_material_layers_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE master_packaging_material_layers_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: master_packaging_material_layers_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: master_packaging_materials; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE master_packaging_materials (
    id bigint NOT NULL,
    component_name character varying(255) NOT NULL,
    material character varying(255),
    manufacturer character varying(255),
    updated_by character varying(100),
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    bom_code character varying(100),
    type character varying(100),
    detailed_type character varying(100),
    detailed_material text,
    weight double precision DEFAULT 0,
    thickness double precision DEFAULT 0,
    specification character varying(255),
    is_multi_layer boolean DEFAULT false,
    created_at timestamp without time zone,
    image_path character varying(1000),
    coating_spec character varying(500),
    printing_spec character varying(500),
    adhesive_spec character varying(500),
    post_processing_spec character varying(500)
);


--
-- Name: master_packaging_materials_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE master_packaging_materials_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: master_packaging_materials_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: medical_device_products; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE medical_device_products (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    item_code character varying(50) NOT NULL,
    product_name character varying(255) NOT NULL,
    english_product_name character varying(255),
    model_name character varying(100),
    device_classification character varying(30) DEFAULT 'CLASS_I'::character varying NOT NULL,
    intended_use text,
    license_number character varying(100),
    udi_di character varying(50),
    udi_pi_type character varying(100) DEFAULT 'LOT,EXPIRY'::character varying,
    is_software boolean DEFAULT false,
    software_version character varying(50),
    is_sterile boolean DEFAULT false,
    sterilization_method character varying(50),
    storage_conditions character varying(100),
    shelf_life_months integer,
    manufacturer character varying(100),
    remarks text,
    active boolean DEFAULT true,
    is_deleted boolean DEFAULT false,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone
);


--
-- Name: medical_device_products_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS medical_device_products_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE medical_device_products ALTER COLUMN id SET DEFAULT nextval('medical_device_products_id_seq');


--
-- Name: ncr_action_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE ncr_action_items (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    ncr_id bigint NOT NULL,
    item_order integer DEFAULT 1,
    action_type character varying(50) DEFAULT 'CORRECTION'::character varying NOT NULL,
    description text NOT NULL,
    assignee character varying(100) NOT NULL,
    due_date date,
    completed_at timestamp without time zone,
    status character varying(50) DEFAULT 'PENDING'::character varying NOT NULL,
    verification_result character varying(50) DEFAULT 'PENDING'::character varying,
    verified_by character varying(100),
    verified_at timestamp without time zone,
    verification_notes text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: ncr_action_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS ncr_action_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE ncr_action_items ALTER COLUMN id SET DEFAULT nextval('ncr_action_items_id_seq');


--
-- Name: ncr_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE ncr_reports (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    ncr_number character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    stage character varying(50) DEFAULT 'INCOMING_INSPECTION'::character varying NOT NULL,
    severity character varying(30) DEFAULT 'MAJOR'::character varying NOT NULL,
    status character varying(50) DEFAULT 'SUBMITTED'::character varying NOT NULL,
    source_type character varying(50) DEFAULT 'WMS_INBOUND'::character varying,
    source_record_id bigint,
    item_code character varying(100) NOT NULL,
    product_name character varying(255) NOT NULL,
    lot_number character varying(100),
    affected_quantity numeric(15,3) DEFAULT 0,
    unit character varying(30) DEFAULT 'EA'::character varying,
    supplier_name character varying(150),
    occurred_date date NOT NULL,
    discovered_by character varying(100),
    defect_type character varying(100),
    defect_description text NOT NULL,
    immediate_action text,
    quarantine_status character varying(50) DEFAULT 'QUARANTINED'::character varying NOT NULL,
    quarantine_location character varying(150),
    root_cause_analysis text,
    disposition_type character varying(50) DEFAULT 'PENDING'::character varying NOT NULL,
    disposition_details text,
    disposition_approved_by character varying(100),
    disposition_approved_at timestamp without time zone,
    rework_instructions text,
    concession_justification text,
    capa_required boolean DEFAULT false NOT NULL,
    capa_status character varying(50) DEFAULT 'NOT_REQUIRED'::character varying NOT NULL,
    capa_reference_id character varying(50),
    capa_rationale text,
    closed_by character varying(100),
    closed_at timestamp without time zone,
    closure_remarks text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: ncr_reports_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS ncr_reports_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE ncr_reports ALTER COLUMN id SET DEFAULT nextval('ncr_reports_id_seq');


--
-- Name: notification_number_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE notification_number_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: notification_rules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE notification_rules (
    id bigint NOT NULL,
    event_type character varying(30) NOT NULL,
    channel character varying(20) NOT NULL,
    is_active boolean DEFAULT true NOT NULL
);


--
-- Name: notification_rules_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE notification_rules_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: notification_rules_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: notification_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE notification_settings (
    id bigint NOT NULL,
    setting_key character varying(100),
    event_type character varying(100),
    event_name character varying(255),
    display_name character varying(255),
    recipient_role character varying(100),
    target_roles character varying(255),
    email_enabled boolean DEFAULT true,
    in_app_enabled boolean DEFAULT true,
    description text,
    source_domain character varying(100),
    source_action character varying(50) DEFAULT 'CREATE'::character varying
);


--
-- Name: notification_settings_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE notification_settings_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: notification_settings_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE notifications (
    id bigint NOT NULL,
    notification_number character varying(50) NOT NULL,
    title character varying(255) NOT NULL,
    message text NOT NULL,
    type character varying(50) NOT NULL,
    target_username character varying(100),
    target_role character varying(100),
    target_company_name character varying(100),
    is_read boolean DEFAULT false NOT NULL,
    read_at timestamp without time zone,
    link_url character varying(255),
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: notifications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE notifications_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: notifications_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: official_record_policies; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE official_record_policies (
    id bigint NOT NULL,
    policy_code character varying(50) NOT NULL,
    policy_title character varying(200) NOT NULL,
    record_category character varying(50) NOT NULL,
    official_original_type character varying(50) NOT NULL,
    storage_format character varying(200),
    retention_period_years integer NOT NULL,
    retention_period_criteria character varying(300),
    legal_basis character varying(300),
    disposal_procedure text,
    is_hybrid_signed_paper_required boolean DEFAULT false NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    effective_date date,
    approved_by character varying(100),
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: official_record_policies_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS official_record_policies_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE official_record_policies ALTER COLUMN id SET DEFAULT nextval('official_record_policies_id_seq');


--
-- Name: packaging_components; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_components (
    id bigint NOT NULL,
    product_id bigint NOT NULL,
    component_name character varying(255) NOT NULL,
    material_type character varying(50) DEFAULT 'OTHER'::character varying NOT NULL
);


--
-- Name: packaging_components_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_components_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_components_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_layers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_layers (
    id bigint NOT NULL,
    component_id bigint NOT NULL,
    layer_order integer NOT NULL,
    layer_type character varying(50) NOT NULL,
    inner_length_mm double precision NOT NULL,
    inner_width_mm double precision NOT NULL,
    inner_height_mm double precision NOT NULL,
    outer_length_mm double precision NOT NULL,
    outer_width_mm double precision NOT NULL,
    outer_height_mm double precision NOT NULL,
    uses_cushioning_material boolean DEFAULT false NOT NULL
);


--
-- Name: packaging_layers_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_layers_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_layers_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_method_images; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_method_images (
    id bigint NOT NULL,
    packaging_spec_id bigint NOT NULL,
    image_url character varying(500) NOT NULL,
    display_order double precision DEFAULT 1000.0,
    layout_width_px integer DEFAULT 400,
    layout_height_px integer DEFAULT 300,
    annotations_json text,
    caption_text text,
    thumbnail_url character varying(500),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    image_path character varying(500)
);


--
-- Name: packaging_method_images_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_method_images_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_method_images_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_method_template_steps; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_method_template_steps (
    id bigint NOT NULL,
    step_number integer,
    instruction text,
    image_url character varying(500),
    template_id bigint
);


--
-- Name: packaging_method_template_steps_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_method_template_steps_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_method_template_steps_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_method_templates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_method_templates (
    id bigint NOT NULL,
    product_type character varying(50) NOT NULL,
    method_description text,
    updated_by character varying(100),
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    created_at timestamp without time zone
);


--
-- Name: packaging_method_templates_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_method_templates_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_method_templates_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_space_rules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_space_rules (
    id bigint NOT NULL,
    rule_key character varying(60) NOT NULL,
    country_code character varying(10) NOT NULL,
    rule_name character varying(150) NOT NULL,
    max_ratio_pct double precision,
    exempt_volume_ml double precision,
    cushion_allowance_mm double precision,
    count_void_fill_as_empty boolean DEFAULT false NOT NULL,
    max_layers integer,
    law_name character varying(255),
    effective_date character varying(30),
    notes text,
    updated_by character varying(100),
    updated_at timestamp without time zone
);


--
-- Name: packaging_space_rules_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS packaging_space_rules_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE packaging_space_rules ALTER COLUMN id SET DEFAULT nextval('packaging_space_rules_id_seq');


--
-- Name: packaging_spec_bom_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_spec_bom_items (
    id bigint NOT NULL,
    packaging_spec_id bigint NOT NULL,
    master_material_id bigint NOT NULL,
    specification character varying(500),
    usage_count double precision,
    sort_order integer
);


--
-- Name: packaging_spec_bom_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_spec_bom_items_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_spec_bom_items_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_spec_components; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_spec_components (
    id bigint NOT NULL,
    spec_id bigint NOT NULL,
    component_name character varying(255),
    spec_details text,
    size_dimension character varying(255),
    quantity integer,
    supplier character varying(255),
    remarks text,
    bom_code character varying(255),
    weight double precision,
    image_path character varying(1000),
    coating_spec character varying(500),
    printing_spec character varying(500),
    adhesive_spec character varying(500),
    post_processing_spec character varying(500)
);


--
-- Name: packaging_spec_components_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_spec_components_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_spec_components_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_spec_revisions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_spec_revisions (
    id bigint NOT NULL,
    spec_id bigint NOT NULL,
    revision_no integer,
    content text,
    revision_date date,
    revision_author character varying(255)
);


--
-- Name: packaging_spec_revisions_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_spec_revisions_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_spec_revisions_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: packaging_specifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE packaging_specifications (
    id bigint NOT NULL,
    product_id bigint,
    packaging_method_text text,
    packaging_method_image character varying(500),
    version integer DEFAULT 1,
    revision_notes text,
    last_modified_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    inbox_spec text,
    zipper_bag_spec text,
    outbox_spec text,
    pallet_stacking_spec text,
    pallet_type character varying(50),
    lot_and_expiry_format character varying(500),
    signature_json text,
    apply_channel_sticker boolean DEFAULT false,
    approval_chain_json text,
    barcode character varying(255),
    lab_number character varying(255),
    planner_name character varying(255),
    designer_name character varying(255),
    qc_name character varying(255),
    management_type character varying(255),
    barcode_manager character varying(255),
    marking_method character varying(255),
    marking_standard text,
    outbox_layout_image character varying(500),
    marking_location_image character varying(500),
    inbox_type character varying(255),
    inbox_qty integer,
    inbox_size character varying(255),
    inbox_tape_banding character varying(255),
    inbox_interlayer_sheet character varying(255),
    inbox_material character varying(255),
    inbox_remarks character varying(255),
    outbox_type character varying(255),
    outbox_qty integer,
    outbox_size character varying(255),
    outbox_tape_banding character varying(255),
    outbox_interlayer_sheet character varying(255),
    outbox_material character varying(255),
    outbox_remarks character varying(255),
    pallet_type_str character varying(255),
    pallet_stacking_method character varying(255),
    pallet_size character varying(255),
    pallet_height_limit character varying(255),
    pallet_precautions text,
    inbox_layout_image character varying(500),
    outbox_layout_image_file character varying(500),
    pallet_layout_image character varying(500),
    one_outbox_weight double precision,
    one_pallet_weight double precision,
    one_pallet_height double precision,
    remarks text,
    last_modified_at timestamp without time zone,
    container_marking_type character varying(20),
    container_marking_standard text,
    unit_box_marking_type character varying(20),
    unit_box_marking_standard text,
    inbox_use_yn character varying(10) DEFAULT 'Y'::character varying,
    inbox_category character varying(50),
    pallet_tier_qty integer,
    pallet_tier_count integer,
    pallet_total_outbox_qty integer,
    pallet_total_quantity integer,
    outbox_barcode_sticker_standard character varying(255),
    outbox_cushioning_standard character varying(255),
    outbox_channel_sticker_standard character varying(255),
    container_marking_display character varying(255),
    container_marking_location character varying(255),
    container_marking_text text,
    container_marking_lot_format character varying(255),
    container_marking_expiry_format character varying(255),
    unit_box_marking_display character varying(255),
    unit_box_marking_location character varying(255),
    unit_box_marking_text text,
    unit_box_marking_lot_format character varying(255),
    unit_box_marking_expiry_format character varying(255),
    inbox_packaging_type character varying(255),
    inbox_tape_method character varying(255),
    outbox_total_qty integer,
    outbox_inbox_qty integer,
    pop_required_standard character varying(255),
    pallet_spec character varying(255),
    pallet_total_product_qty integer,
    inbox_date_format character varying(255),
    outbox_date_format character varying(255),
    pallet_date_format character varying(255),
    inbox_label_marking_rule text,
    outbox_label_marking_rule text,
    pallet_label_marking_rule text,
    inbox_packing_pattern character varying(100),
    outbox_packing_pattern character varying(100),
    pallet_stacking_pattern character varying(100),
    pop_use_yn character varying(10) DEFAULT 'X'::character varying,
    pop_height double precision DEFAULT 35.0,
    air_cap_use_yn character varying(10) DEFAULT 'X'::character varying,
    corner_post_use_yn character varying(10) DEFAULT 'X'::character varying,
    inbox_packing_cols integer,
    inbox_packing_rows integer,
    inbox_packing_layers integer,
    outbox_packing_cols integer,
    outbox_packing_rows integer,
    outbox_packing_layers integer,
    inbox_view_config character varying(255),
    outbox_view_config character varying(255),
    pallet_view_config character varying(255),
    channel_sticker_image_url character varying(500),
    inbox_label_image character varying(500),
    zipper_bag_label_image character varying(500),
    outbox_label_image character varying(500),
    pallet_label_image character varying(500),
    apply_shipping_label boolean DEFAULT true,
    pallet_wrapped_layout_image character varying(500),
    pallet_wrapped_view_config text,
    opt_lock_version bigint DEFAULT 0
);


--
-- Name: packaging_specifications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE packaging_specifications_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: packaging_specifications_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: page_guides; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE page_guides (
    id bigint NOT NULL,
    page_key character varying(100) NOT NULL,
    title character varying(255) NOT NULL,
    sections_json text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: page_guides_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE page_guides_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: page_guides_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: part11_assessment_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE part11_assessment_items (
    id bigint NOT NULL,
    section_code character varying(50) NOT NULL,
    requirement_title character varying(200) NOT NULL,
    regulatory_standard character varying(100) DEFAULT '21 CFR Part 11 / EU Annex 11'::character varying,
    requirement_details text,
    compliance_status character varying(50) NOT NULL,
    implementation_summary text,
    evidence_document character varying(300),
    assessed_by character varying(100),
    assessed_date date,
    verified_by character varying(100),
    display_order integer DEFAULT 1 NOT NULL,
    is_deleted boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: part11_assessment_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS part11_assessment_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE part11_assessment_items ALTER COLUMN id SET DEFAULT nextval('part11_assessment_items_id_seq');


--
-- Name: password_reset_tokens; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE password_reset_tokens (
    id bigint NOT NULL,
    username character varying(100) NOT NULL,
    token_hash character varying(64) NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    used boolean DEFAULT false NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: password_reset_tokens_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE password_reset_tokens_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: password_reset_tokens_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: product_components; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_components (
    id bigint NOT NULL,
    item_code character varying(255),
    product_name character varying(255),
    quantity integer,
    capacity character varying(255),
    weight character varying(255),
    product_id bigint
);


--
-- Name: product_components_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE product_components_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: product_components_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: product_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_history (
    id bigint NOT NULL,
    product_id bigint,
    old_value text,
    new_value text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    modifier_id bigint,
    modifier_username character varying(50),
    modifier_name character varying(100),
    modifier_company character varying(100),
    modifier character varying(255),
    field_name character varying(255),
    modified_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: product_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE product_history_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: product_history_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: product_images; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_images (
    product_id bigint NOT NULL,
    image_path character varying(500) NOT NULL
);


--
-- Name: product_ingredients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_ingredients (
    id bigint NOT NULL,
    product_id bigint,
    kor_name character varying(255),
    inci_name character varying(255),
    content_percent character varying(50),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    eng_name character varying(255),
    content_ppm character varying(50),
    content_ppb character varying(50),
    allergen_mark character varying(255),
    limit_class character varying(255)
);


--
-- Name: product_ingredients_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE product_ingredients_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: product_ingredients_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: product_packaging_certificates; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_packaging_certificates (
    product_id bigint NOT NULL,
    certificate_path character varying(500) NOT NULL
);


--
-- Name: product_recalls; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_recalls (
    id bigint NOT NULL,
    recall_number character varying(50) NOT NULL,
    title character varying(200) NOT NULL,
    recall_class character varying(30) NOT NULL,
    authority_type character varying(30) NOT NULL,
    regulatory_type character varying(30) NOT NULL,
    status character varying(30) DEFAULT 'INITIATED'::character varying NOT NULL,
    item_code character varying(100) NOT NULL,
    product_name character varying(200) NOT NULL,
    lot_number character varying(100) NOT NULL,
    distribution_start_date date,
    distribution_end_date date,
    initiation_date date NOT NULL,
    authority_report_date date,
    authority_approval_number character varying(100),
    recall_reason text NOT NULL,
    health_hazard_assessment text,
    shipped_quantity integer DEFAULT 0 NOT NULL,
    recalled_quantity integer DEFAULT 0 NOT NULL,
    quarantined_quantity integer DEFAULT 0 NOT NULL,
    disposed_quantity integer DEFAULT 0 NOT NULL,
    unretrieved_quantity integer DEFAULT 0 NOT NULL,
    recovery_rate double precision DEFAULT 0.0 NOT NULL,
    disposal_method character varying(200),
    disposal_date date,
    disposal_witness character varying(100),
    assigned_leader character varying(100) NOT NULL,
    capa_id bigint,
    capa_number character varying(50),
    closure_summary text,
    closed_date date,
    closed_by character varying(100),
    is_deleted boolean DEFAULT false,
    created_by character varying(100) NOT NULL,
    updated_by character varying(100) NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    version bigint DEFAULT 0
);


--
-- Name: product_recalls_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS product_recalls_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE product_recalls ALTER COLUMN id SET DEFAULT nextval('product_recalls_id_seq');


--
-- Name: product_sales_channels; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_sales_channels (
    product_id bigint NOT NULL,
    channel_id bigint NOT NULL
);


--
-- Name: product_test_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE product_test_reports (
    id bigint NOT NULL,
    product_id bigint NOT NULL,
    report_name character varying(255),
    file_name character varying(255) NOT NULL,
    file_path character varying(255) NOT NULL,
    file_type character varying(50),
    uploaded_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    is_deleted boolean DEFAULT false,
    deleted_at timestamp without time zone
);


--
-- Name: product_test_reports_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE product_test_reports_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: product_test_reports_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: production_audit; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE production_audit (
    id bigint NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    is_deleted boolean DEFAULT false,
    manufacturer_name character varying(255),
    status character varying(100),
    upload_date timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    item_code character varying(255),
    product_name character varying(255),
    production_date date,
    container_images text,
    box_images text,
    load_images text,
    rejection_reason text,
    is_disclosed boolean DEFAULT false,
    deleted_at timestamp without time zone,
    inbox_images text,
    outbox_images text,
    pallet_images text,
    container_net_weight double precision,
    pallet_total_height_mm double precision
);


--
-- Name: production_audit_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE production_audit_history (
    id bigint NOT NULL,
    audit_id bigint NOT NULL,
    modifier character varying(255),
    modified_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    field_name character varying(100),
    old_value text,
    new_value text,
    modifier_id bigint,
    modifier_username character varying(50),
    modifier_name character varying(100),
    modifier_company character varying(100)
);


--
-- Name: production_audit_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE production_audit_history_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: production_audit_history_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: production_audit_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE production_audit_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: production_audit_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: products; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE products (
    id bigint NOT NULL,
    product_name character varying(255),
    ingredients text,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    version bigint DEFAULT 0,
    is_deleted boolean DEFAULT false,
    active boolean DEFAULT true,
    status character varying(255) DEFAULT '가안'::character varying,
    photo_audit_disclosed boolean DEFAULT false,
    is_parent boolean DEFAULT false,
    is_master boolean DEFAULT false,
    is_planning_set boolean DEFAULT false,
    opened_shelf_life_months integer,
    capacity_fl_oz double precision,
    weight_oz double precision,
    item_code character varying(255),
    brand_id bigint,
    manufacturer_id bigint,
    content_volume_ml double precision,
    content_type character varying(50),
    packaging_material_type character varying(50),
    product_barcode character varying(100),
    outbox_barcode character varying(100),
    english_product_name character varying(255),
    product_type character varying(255),
    shelf_life_months integer,
    manufacturer character varying(255),
    capacity character varying(255),
    weight character varying(255),
    width double precision,
    length double precision,
    height double precision,
    width_inch double precision,
    length_inch double precision,
    height_inch double precision,
    volume double precision,
    lid_material character varying(255),
    body_material character varying(255),
    label_material character varying(255),
    other_material character varying(255),
    has_inbox boolean DEFAULT true,
    inbox_width double precision,
    inbox_length double precision,
    inbox_height double precision,
    inbox_width_inch double precision,
    inbox_length_inch double precision,
    inbox_height_inch double precision,
    inbox_quantity integer,
    inbox_weight double precision,
    inbox_weight_lbs double precision,
    outbox_width double precision,
    outbox_length double precision,
    outbox_height double precision,
    outbox_width_inch double precision,
    outbox_length_inch double precision,
    outbox_height_inch double precision,
    outbox_quantity integer,
    outbox_weight double precision,
    outbox_weight_lbs double precision,
    pallet_width double precision,
    pallet_length double precision,
    pallet_height double precision,
    pallet_width_inch double precision,
    pallet_length_inch double precision,
    pallet_height_inch double precision,
    pallet_quantity integer,
    recycle_grade character varying(255),
    recycle_eval_no character varying(255),
    recycle_material character varying(255),
    manufacturer_container character varying(255),
    manufacturer_label character varying(255),
    manufacturer_outer_box character varying(255),
    manufacturer_etc character varying(255),
    material_body character varying(255),
    weight_body double precision,
    material_label character varying(255),
    weight_label double precision,
    material_cap character varying(255),
    weight_cap double precision,
    material_sealing character varying(255),
    weight_sealing double precision,
    material_pump character varying(255),
    weight_pump double precision,
    material_outer_box character varying(255),
    weight_outer_box double precision,
    material_tool character varying(255),
    weight_tool double precision,
    material_packing character varying(255),
    weight_packing double precision,
    material_etc character varying(255),
    weight_etc double precision,
    material_remarks text,
    image_path character varying(255),
    cert_standard character varying(255),
    cert_msds character varying(255),
    cert_function character varying(255),
    cert_expiry character varying(255),
    parent_item_code character varying(255),
    deleted_at timestamp without time zone,
    certificate_path character varying(255),
    inbox_barcode character varying(100),
    product_family character varying(30) DEFAULT 'COSMETICS'::character varying,
    dimensions_status character varying(255) DEFAULT '가안'::character varying
);


--
-- Name: products_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE products_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: products_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: quality_agreements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE quality_agreements (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    agreement_number character varying(50) NOT NULL,
    manufacturer_id bigint NOT NULL,
    qualification_id bigint,
    title character varying(255) NOT NULL,
    agreement_type character varying(50) DEFAULT 'CONTRACT_MANUFACTURING'::character varying NOT NULL,
    effective_date date NOT NULL,
    expiry_date date NOT NULL,
    retention_expiry_date date NOT NULL,
    auto_renewal boolean DEFAULT false,
    renewal_notice_days integer DEFAULT 60,
    agreement_status character varying(30) DEFAULT 'ACTIVE'::character varying NOT NULL,
    change_notification_obligation text,
    audit_rights_confirmed boolean DEFAULT true,
    agreement_doc_url character varying(500),
    document_file_name character varying(255),
    notes text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: quality_agreements_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS quality_agreements_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE quality_agreements ALTER COLUMN id SET DEFAULT nextval('quality_agreements_id_seq');


--
-- Name: quality_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE quality_reports (
    id bigint NOT NULL,
    wms_inbound_id bigint NOT NULL,
    inspection_date timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    is_passed boolean,
    remark text,
    inspector character varying(255)
);


--
-- Name: quality_reports_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE quality_reports_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: quality_reports_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: regulatory_ingredients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE regulatory_ingredients (
    id bigint NOT NULL,
    korean_name text,
    inci_name text,
    cas_number text,
    synonym text,
    remarks text,
    origin character varying(255),
    kr_status character varying(100),
    kr_limit double precision,
    eu_status character varying(100),
    eu_limit double precision,
    us_status character varying(100),
    us_limit double precision,
    cn_status character varying(100),
    cn_limit double precision,
    jp_status character varying(100),
    jp_limit double precision,
    source_api character varying(255),
    last_updated timestamp without time zone
);


--
-- Name: regulatory_ingredients_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE regulatory_ingredients_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: regulatory_ingredients_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: risk_assessments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE risk_assessments (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    assessment_no character varying(50) NOT NULL,
    title character varying(200) NOT NULL,
    product_id bigint,
    product_code character varying(50),
    product_name character varying(200) NOT NULL,
    target_family character varying(30) DEFAULT 'MEDICAL_DEVICE'::character varying NOT NULL,
    risk_phase character varying(30) DEFAULT 'DESIGN'::character varying NOT NULL,
    version_tag character varying(20) DEFAULT '1.0'::character varying NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    author character varying(100) NOT NULL,
    reviewer character varying(100),
    approver character varying(100),
    assessment_date date NOT NULL,
    approval_date date,
    scope_description text,
    overall_residual_risk_acceptable boolean DEFAULT true,
    overall_conclusion text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: risk_assessments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS risk_assessments_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE risk_assessments ALTER COLUMN id SET DEFAULT nextval('risk_assessments_id_seq');


--
-- Name: risk_hazard_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE risk_hazard_items (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    assessment_id bigint NOT NULL,
    item_no character varying(50) NOT NULL,
    category character varying(30) DEFAULT 'ELECTRICAL'::character varying NOT NULL,
    hazard character varying(255) NOT NULL,
    hazardous_situation text NOT NULL,
    harm text NOT NULL,
    initial_severity integer DEFAULT 3 NOT NULL,
    initial_probability integer DEFAULT 3 NOT NULL,
    initial_risk_score integer DEFAULT 9 NOT NULL,
    initial_acceptability character varying(30) DEFAULT 'ALARP'::character varying NOT NULL,
    control_category character varying(30) DEFAULT 'INHERENT_SAFETY'::character varying NOT NULL,
    control_measures text NOT NULL,
    control_status character varying(30) DEFAULT 'COMPLETED'::character varying NOT NULL,
    verification_method character varying(255),
    verification_result character varying(50) DEFAULT 'PASS'::character varying,
    residual_severity integer DEFAULT 2 NOT NULL,
    residual_probability integer DEFAULT 1 NOT NULL,
    residual_risk_score integer DEFAULT 2 NOT NULL,
    residual_acceptability character varying(30) DEFAULT 'ACCEPTABLE'::character varying NOT NULL,
    benefit_risk_needed boolean DEFAULT false,
    benefit_risk_summary text,
    remarks text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: risk_hazard_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS risk_hazard_items_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE risk_hazard_items ALTER COLUMN id SET DEFAULT nextval('risk_hazard_items_id_seq');


--
-- Name: roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE roles (
    id bigint NOT NULL,
    role_key character varying(50) NOT NULL,
    display_name character varying(100) NOT NULL,
    description text,
    is_system_role boolean DEFAULT false,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    allowed_menus text,
    dashboard_layout_id bigint,
    allowed_permissions text
);


--
-- Name: roles_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE roles_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: roles_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: sales_channels; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE sales_channels (
    id bigint NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(255),
    active boolean DEFAULT true,
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    channel_code character varying(50),
    pallet_type character varying(100),
    pallet_spec character varying(255),
    channel_sticker_required boolean DEFAULT false,
    max_stack_height_mm integer DEFAULT 1500,
    pad_and_frame_required boolean DEFAULT false,
    exp_date_format character varying(50),
    special_notes text,
    is_deleted boolean DEFAULT false,
    pop_required boolean,
    cushioning_standard character varying(255),
    unit_box_marking_rule text,
    inbox_label_marking_rule text,
    outbox_label_marking_rule text,
    pallet_label_marking_rule text,
    set_container_marking_display text,
    set_unit_box_marking_rule text,
    set_inbox_label_marking_rule text,
    set_outbox_label_marking_rule text,
    set_pallet_label_marking_rule text,
    set_cushioning_standard character varying(500),
    set_pallet_height_limit character varying(100),
    set_channel_sticker_standard character varying(500),
    inbox_date_format character varying(255),
    outbox_date_format character varying(255),
    pallet_date_format character varying(255)
);


--
-- Name: sales_channels_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE sales_channels_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: sales_channels_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: screen_form_field; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE screen_form_field (
    id bigint NOT NULL,
    sub_page_id bigint NOT NULL,
    field_key character varying(50) NOT NULL,
    label character varying(50) NOT NULL,
    field_type character varying(20) NOT NULL,
    relation_source_id bigint,
    is_required boolean DEFAULT false,
    display_order integer DEFAULT 0,
    max_file_count integer DEFAULT 5,
    accepted_file_types character varying(100)
);


--
-- Name: screen_form_field_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE screen_form_field_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: screen_form_field_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: screen_grid_column; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE screen_grid_column (
    id bigint NOT NULL,
    screen_id bigint NOT NULL,
    field_key character varying(50) NOT NULL,
    label character varying(50) NOT NULL,
    field_type character varying(20) NOT NULL,
    relation_source_id bigint,
    width integer,
    sortable boolean DEFAULT true,
    editable boolean DEFAULT false,
    display_order integer DEFAULT 0,
    is_measure boolean DEFAULT false,
    is_dimension boolean DEFAULT false,
    aggregation_type character varying(10),
    is_primary_date boolean DEFAULT false,
    is_excluded_from_dashboard boolean DEFAULT false
);


--
-- Name: screen_grid_column_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE screen_grid_column_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: screen_grid_column_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: screen_grid_user_view; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE screen_grid_user_view (
    id bigint NOT NULL,
    screen_id bigint NOT NULL,
    user_id bigint NOT NULL,
    column_id bigint NOT NULL,
    is_visible boolean DEFAULT true,
    column_order integer
);


--
-- Name: screen_grid_user_view_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE screen_grid_user_view_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: screen_grid_user_view_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: screen_search_field; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE screen_search_field (
    id bigint NOT NULL,
    screen_id bigint NOT NULL,
    catalog_id bigint NOT NULL,
    display_order integer DEFAULT 0
);


--
-- Name: screen_search_field_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE screen_search_field_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: screen_search_field_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: screen_sub_page; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE screen_sub_page (
    id bigint NOT NULL,
    parent_screen_id bigint NOT NULL,
    page_type character varying(20) DEFAULT 'MODAL'::character varying,
    button_label character varying(50)
);


--
-- Name: screen_sub_page_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE screen_sub_page_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: screen_sub_page_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: search_field_catalog; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE search_field_catalog (
    id bigint NOT NULL,
    catalog_key character varying(50) NOT NULL,
    label character varying(50) NOT NULL,
    field_type character varying(20) NOT NULL,
    component_key character varying(50) NOT NULL,
    relation_source_id bigint
);


--
-- Name: search_field_catalog_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE search_field_catalog_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: search_field_catalog_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: space_ratio_check_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE space_ratio_check_logs (
    id bigint NOT NULL,
    product_id bigint,
    item_code character varying(255),
    product_name character varying(255),
    checked_at timestamp without time zone NOT NULL,
    request_json text,
    results_json text,
    username character varying(255)
);


--
-- Name: space_ratio_check_logs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE space_ratio_check_logs_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: space_ratio_check_logs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: spring_session; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE spring_session (
    primary_id text NOT NULL,
    session_id text NOT NULL,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name text
);


--
-- Name: spring_session_attributes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE spring_session_attributes (
    session_primary_id text NOT NULL,
    attribute_name text NOT NULL,
    attribute_bytes bytea NOT NULL
);


--
-- Name: stored_files; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE stored_files (
    file_path character varying(500) NOT NULL,
    file_name character varying(255) NOT NULL,
    content_type character varying(100),
    file_size bigint,
    file_data bytea NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    manufacturer_id bigint
);


--
-- Name: supplier_evaluations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE supplier_evaluations (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    qualification_id bigint NOT NULL,
    evaluation_year integer NOT NULL,
    evaluation_period character varying(20) DEFAULT 'ANNUAL'::character varying NOT NULL,
    quality_score integer DEFAULT 0 NOT NULL,
    delivery_score integer DEFAULT 0 NOT NULL,
    compliance_score integer DEFAULT 0 NOT NULL,
    service_score integer DEFAULT 0 NOT NULL,
    total_score integer DEFAULT 0 NOT NULL,
    evaluation_grade character varying(20) DEFAULT 'GRADE_B'::character varying NOT NULL,
    evaluation_date date NOT NULL,
    evaluator_name character varying(100) NOT NULL,
    evaluator_department character varying(100),
    evaluation_summary text,
    corrective_action_required boolean DEFAULT false,
    action_details text,
    capa_id bigint,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: supplier_evaluations_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS supplier_evaluations_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE supplier_evaluations ALTER COLUMN id SET DEFAULT nextval('supplier_evaluations_id_seq');


--
-- Name: supplier_qualifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE supplier_qualifications (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    supplier_code character varying(50) NOT NULL,
    manufacturer_id bigint NOT NULL,
    supplier_type character varying(50) DEFAULT 'RAW_MATERIAL'::character varying NOT NULL,
    approval_status character varying(50) DEFAULT 'PENDING_QUALIFICATION'::character varying NOT NULL,
    supplier_grade character varying(20) DEFAULT 'GRADE_B'::character varying NOT NULL,
    risk_level character varying(20) DEFAULT 'MEDIUM'::character varying,
    iso_certifications character varying(255),
    business_registration_number character varying(50),
    initial_approval_date date,
    last_audit_date date,
    next_evaluation_date date,
    scope_of_supply text,
    qualification_notes text,
    approved_by character varying(100),
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: supplier_qualifications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS supplier_qualifications_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE supplier_qualifications ALTER COLUMN id SET DEFAULT nextval('supplier_qualifications_id_seq');


--
-- Name: system_page_guides; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE system_page_guides (
    id bigint NOT NULL,
    page_key character varying(255) NOT NULL,
    title character varying(255) NOT NULL,
    sections_json text,
    content text,
    updated_by character varying(255),
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: system_page_guides_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE system_page_guides_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: system_page_guides_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: system_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE system_settings (
    setting_key character varying(100) NOT NULL,
    setting_value text NOT NULL,
    description character varying(255),
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP
);


--
-- Name: traceability_batches; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE traceability_batches (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    batch_number character varying(100) NOT NULL,
    batch_stage character varying(50) DEFAULT 'RAW_MATERIAL'::character varying NOT NULL,
    item_code character varying(100) NOT NULL,
    item_name character varying(255) NOT NULL,
    item_category character varying(50) DEFAULT 'COSMETICS'::character varying NOT NULL,
    specification character varying(255),
    quantity numeric(15,3) DEFAULT 0.000 NOT NULL,
    remaining_quantity numeric(15,3) DEFAULT 0.000 NOT NULL,
    unit character varying(20) DEFAULT 'EA'::character varying NOT NULL,
    manufacturing_date date,
    expiration_date date,
    supplier_or_manufacturer character varying(255),
    manufacturing_line character varying(100),
    storage_location character varying(100),
    quality_status character varying(50) DEFAULT 'QUARANTINE'::character varying NOT NULL,
    coa_number character varying(100),
    coa_file_url character varying(500),
    notes text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: traceability_batches_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS traceability_batches_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE traceability_batches ALTER COLUMN id SET DEFAULT nextval('traceability_batches_id_seq');


--
-- Name: traceability_links; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE traceability_links (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    parent_batch_number character varying(100) NOT NULL,
    child_batch_number character varying(100) NOT NULL,
    process_step character varying(100) DEFAULT '투입조제'::character varying NOT NULL,
    input_quantity numeric(15,3) DEFAULT 0.000 NOT NULL,
    input_unit character varying(20) DEFAULT 'EA'::character varying NOT NULL,
    yield_ratio numeric(7,2) DEFAULT 100.00,
    link_date date NOT NULL,
    operator_name character varying(100),
    notes text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: traceability_links_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS traceability_links_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE traceability_links ALTER COLUMN id SET DEFAULT nextval('traceability_links_id_seq');


--
-- Name: training_courses; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE training_courses (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    course_code character varying(50) NOT NULL,
    course_name character varying(200) NOT NULL,
    category character varying(30) NOT NULL,
    target_family character varying(30) DEFAULT 'COMMON'::character varying NOT NULL,
    target_audience character varying(200),
    cycle_months integer DEFAULT 12 NOT NULL,
    passing_score integer DEFAULT 70 NOT NULL,
    training_hours double precision DEFAULT 2.0,
    is_required boolean DEFAULT true NOT NULL,
    instructor character varying(100),
    description text,
    material_url character varying(500),
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: training_courses_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS training_courses_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE training_courses ALTER COLUMN id SET DEFAULT nextval('training_courses_id_seq');


--
-- Name: training_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE training_records (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    record_no character varying(50) NOT NULL,
    course_id bigint NOT NULL,
    course_code character varying(50) NOT NULL,
    course_name character varying(200) NOT NULL,
    category character varying(30) NOT NULL,
    target_family character varying(30) DEFAULT 'COMMON'::character varying NOT NULL,
    user_id bigint,
    username character varying(100) NOT NULL,
    trainee_name character varying(100) NOT NULL,
    department character varying(100),
    "position" character varying(100),
    training_date date NOT NULL,
    expiry_date date,
    completion_status character varying(30) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    score integer,
    is_passed boolean DEFAULT false,
    evaluation_method character varying(30) DEFAULT 'WRITTEN_TEST'::character varying,
    effectiveness_evaluation character varying(30) DEFAULT 'PENDING'::character varying,
    effectiveness_evaluator character varying(100),
    effectiveness_date date,
    effectiveness_notes text,
    certificate_url character varying(500),
    certificate_file_name character varying(255),
    certificate_file_size bigint,
    remarks text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: training_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS training_records_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE training_records ALTER COLUMN id SET DEFAULT nextval('training_records_id_seq');


--
-- Name: user_qualifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE user_qualifications (
    id bigint NOT NULL,
    version bigint DEFAULT 0,
    user_id bigint,
    username character varying(100) NOT NULL,
    user_name character varying(100) NOT NULL,
    department character varying(100),
    "position" character varying(100),
    qualification_name character varying(150) NOT NULL,
    qualification_type character varying(30) NOT NULL,
    qualification_status character varying(30) DEFAULT 'QUALIFIED'::character varying NOT NULL,
    certified_date date NOT NULL,
    expiry_date date,
    required_course_code character varying(50),
    certificate_number character varying(100),
    authorizer_name character varying(100),
    remarks text,
    is_deleted boolean DEFAULT false NOT NULL,
    deleted_at timestamp without time zone,
    created_at timestamp without time zone,
    updated_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100)
);


--
-- Name: user_qualifications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS user_qualifications_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE user_qualifications ALTER COLUMN id SET DEFAULT nextval('user_qualifications_id_seq');


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE users (
    id bigint NOT NULL,
    username character varying(100),
    password character varying(255),
    role character varying(50),
    name character varying(255),
    company_name character varying(255),
    department character varying(255),
    failed_attempts integer DEFAULT 0,
    locked boolean DEFAULT false,
    email_verified boolean DEFAULT false,
    verification_token character varying(255),
    manufacturer_id bigint,
    created_at timestamp without time zone,
    "position" character varying(255),
    email character varying(255),
    phone character varying(255),
    enabled boolean DEFAULT true,
    password_reset_required boolean DEFAULT false,
    last_login timestamp without time zone
);


--
-- Name: users_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE users_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: users_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: vigilance_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE vigilance_reports (
    id bigint NOT NULL,
    report_number character varying(50) NOT NULL,
    title character varying(200) NOT NULL,
    authority_type character varying(30) NOT NULL,
    regulatory_type character varying(30) NOT NULL,
    report_classification character varying(50) NOT NULL,
    incident_severity character varying(40) NOT NULL,
    source_type character varying(40) NOT NULL,
    source_id bigint,
    source_number character varying(50),
    source_description text,
    item_code character varying(100),
    product_name character varying(200),
    lot_number character varying(100),
    is_lot_unknown boolean DEFAULT false,
    awareness_date date NOT NULL,
    due_date date NOT NULL,
    submission_date date,
    submission_status character varying(30) DEFAULT 'DRAFT'::character varying NOT NULL,
    authority_submission_number character varying(100),
    incident_description text NOT NULL,
    patient_impact text,
    preliminary_causality text,
    reporter_name character varying(100),
    reported_to_department character varying(100),
    action_taken text,
    capa_required boolean DEFAULT false,
    capa_id bigint,
    capa_number character varying(50),
    is_deleted boolean DEFAULT false,
    created_by character varying(100) NOT NULL,
    updated_by character varying(100) NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    version bigint DEFAULT 0
);


--
-- Name: vigilance_reports_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE IF NOT EXISTS vigilance_reports_id_seq START WITH 1 INCREMENT BY 1;
ALTER TABLE vigilance_reports ALTER COLUMN id SET DEFAULT nextval('vigilance_reports_id_seq');


--
-- Name: widget_catalog; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE widget_catalog (
    id bigint NOT NULL,
    widget_type character varying(30) NOT NULL,
    compatible_data_type character varying(20),
    component_key character varying(50) NOT NULL,
    design_token character varying(50)
);


--
-- Name: widget_catalog_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE widget_catalog_id_seq
    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: widget_catalog_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: wms_inbound; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE wms_inbound (
    id bigint NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    grn_number character varying(255),
    is_deleted boolean DEFAULT false,
    coa_file_url text,
    coa_file_url_eng text,
    coa_decision_date character varying(255),
    test_report_numbers text,
    remark text,
    overall_status character varying(255),
    inbound_inspection_status character varying(255) DEFAULT '검사대기'::character varying,
    control_sample_remarks text,
    final_inspection_remarks text,
    mfr_remarks text,
    manufacturer character varying(255),
    inbound_date timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted_at timestamp without time zone,
    item_code character varying(255),
    product_name character varying(255),
    quantity integer,
    lot_number character varying(255),
    expiration_date character varying(255),
    specific_gravity double precision,
    inbound_inspection_result character varying(255),
    control_sample_status character varying(255),
    final_inspection_result character varying(255),
    quality_decision_date character varying(255),
    last_modified_at timestamp without time zone,
    last_modified_by character varying(255),
    mfg_date character varying(50)
);


--
-- Name: wms_inbound_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE wms_inbound_history (
    id bigint NOT NULL,
    inbound_id bigint,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    modifier_id bigint,
    modifier_username character varying(50),
    modifier_name character varying(100),
    modifier_company character varying(100),
    wms_inbound_id bigint,
    modifier character varying(255),
    field_name character varying(255),
    modified_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    change_log text,
    old_value text,
    new_value text
);


--
-- Name: wms_inbound_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE wms_inbound_history_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: wms_inbound_history_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: wms_inbound_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE wms_inbound_id_seq

    START WITH 1
    INCREMENT BY 1


    CACHE 1;


--
-- Name: wms_inbound_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--



--
-- Name: access_logs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE access_logs ALTER COLUMN id SET DEFAULT nextval('access_logs_id_seq');


--
-- Name: announcement_categories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE announcement_categories ALTER COLUMN id SET DEFAULT nextval('announcement_categories_id_seq');


--
-- Name: announcements id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE announcements ALTER COLUMN id SET DEFAULT nextval('announcements_id_seq');


--
-- Name: approval_doc_types id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE approval_doc_types ALTER COLUMN id SET DEFAULT nextval('approval_doc_types_id_seq');


--
-- Name: approval_document_reads id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE approval_document_reads ALTER COLUMN id SET DEFAULT nextval('approval_document_reads_id_seq');


--
-- Name: approval_documents id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE approval_documents ALTER COLUMN id SET DEFAULT nextval('approval_documents_id_seq');


--
-- Name: approval_history_logs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE approval_history_logs ALTER COLUMN id SET DEFAULT nextval('approval_history_logs_id_seq');


--
-- Name: approval_step_instances id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE approval_step_instances ALTER COLUMN id SET DEFAULT nextval('approval_step_instances_id_seq');


--
-- Name: approval_template_steps id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE approval_template_steps ALTER COLUMN id SET DEFAULT nextval('approval_template_steps_id_seq');


--
-- Name: approval_templates id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE approval_templates ALTER COLUMN id SET DEFAULT nextval('approval_templates_id_seq');


--
-- Name: audit_logs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE audit_logs ALTER COLUMN id SET DEFAULT nextval('audit_logs_id_seq');


--
-- Name: bom_categories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE bom_categories ALTER COLUMN id SET DEFAULT nextval('bom_categories_id_seq');


--
-- Name: brands id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE brands ALTER COLUMN id SET DEFAULT nextval('brands_id_seq');


--
-- Name: bug_reports id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE bug_reports ALTER COLUMN id SET DEFAULT nextval('bug_reports_id_seq');


--
-- Name: channel_note_categories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE channel_note_categories ALTER COLUMN id SET DEFAULT nextval('channel_note_categories_id_seq');


--
-- Name: channel_special_notes id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE channel_special_notes ALTER COLUMN id SET DEFAULT nextval('channel_special_notes_id_seq');


--
-- Name: channel_sticker_images id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE channel_sticker_images ALTER COLUMN id SET DEFAULT nextval('channel_sticker_images_id_seq');


--
-- Name: claim_history id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE claim_history ALTER COLUMN id SET DEFAULT nextval('claim_history_id_seq');


--
-- Name: claim_photos id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE claim_photos ALTER COLUMN id SET DEFAULT nextval('claim_photos_id_seq');


--
-- Name: claims id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE claims ALTER COLUMN id SET DEFAULT nextval('claims_id_seq');


--
-- Name: coa_request_logs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE coa_request_logs ALTER COLUMN id SET DEFAULT nextval('coa_request_logs_id_seq');


--
-- Name: custom_document_types id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE custom_document_types ALTER COLUMN id SET DEFAULT nextval('custom_document_types_id_seq');


--
-- Name: dashboard_layouts id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE dashboard_layouts ALTER COLUMN id SET DEFAULT nextval('dashboard_layouts_id_seq');


--
-- Name: dashboard_widget id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE dashboard_widget ALTER COLUMN id SET DEFAULT nextval('dashboard_widget_id_seq');


--
-- Name: department_roles id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE department_roles ALTER COLUMN id SET DEFAULT nextval('department_roles_id_seq');


--
-- Name: departments id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE departments ALTER COLUMN id SET DEFAULT nextval('departments_id_seq');


--
-- Name: document_request_logs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE document_request_logs ALTER COLUMN id SET DEFAULT nextval('document_request_logs_id_seq');


--
-- Name: document_requirement_histories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE document_requirement_histories ALTER COLUMN id SET DEFAULT nextval('document_requirement_histories_id_seq');


--
-- Name: document_requirements id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE document_requirements ALTER COLUMN id SET DEFAULT nextval('document_requirements_id_seq');


--
-- Name: dynamic_attachment id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE dynamic_attachment ALTER COLUMN id SET DEFAULT nextval('dynamic_attachment_id_seq');


--
-- Name: dynamic_dashboard id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE dynamic_dashboard ALTER COLUMN id SET DEFAULT nextval('dynamic_dashboard_id_seq');


--
-- Name: dynamic_menu id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu ALTER COLUMN id SET DEFAULT nextval('dynamic_menu_id_seq');


--
-- Name: dynamic_menu_permission id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu_permission ALTER COLUMN id SET DEFAULT nextval('dynamic_menu_permission_id_seq');


--
-- Name: dynamic_screen id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE dynamic_screen ALTER COLUMN id SET DEFAULT nextval('dynamic_screen_id_seq');


--
-- Name: ingredient_limit_details id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ingredient_limit_details ALTER COLUMN id SET DEFAULT nextval('ingredient_limit_details_id_seq');


--
-- Name: ingredient_precaution_rules id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ingredient_precaution_rules ALTER COLUMN id SET DEFAULT nextval('ingredient_precaution_rules_id_seq');


--
-- Name: ingredient_regulation_histories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ingredient_regulation_histories ALTER COLUMN id SET DEFAULT nextval('ingredient_regulation_histories_id_seq');


--
-- Name: mail_categories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE mail_categories ALTER COLUMN id SET DEFAULT nextval('mail_categories_id_seq');


--
-- Name: mail_dispatch_histories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE mail_dispatch_histories ALTER COLUMN id SET DEFAULT nextval('mail_dispatch_histories_id_seq');


--
-- Name: mail_templates id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE mail_templates ALTER COLUMN id SET DEFAULT nextval('mail_templates_id_seq');


--
-- Name: manufacturer_categories id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_categories ALTER COLUMN id SET DEFAULT nextval('manufacturer_categories_id_seq');


--
-- Name: manufacturer_files id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_files ALTER COLUMN id SET DEFAULT nextval('manufacturer_files_id_seq');


--
-- Name: manufacturer_invite_tokens id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_invite_tokens ALTER COLUMN id SET DEFAULT nextval('manufacturer_invite_tokens_id_seq');


--
-- Name: manufacturers id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE manufacturers ALTER COLUMN id SET DEFAULT nextval('manufacturers_id_seq');


--
-- Name: master_data_source id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE master_data_source ALTER COLUMN id SET DEFAULT nextval('master_data_source_id_seq');


--
-- Name: master_packaging_material_layers id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE master_packaging_material_layers ALTER COLUMN id SET DEFAULT nextval('master_packaging_material_layers_id_seq');


--
-- Name: master_packaging_materials id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE master_packaging_materials ALTER COLUMN id SET DEFAULT nextval('master_packaging_materials_id_seq');


--
-- Name: notification_rules id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE notification_rules ALTER COLUMN id SET DEFAULT nextval('notification_rules_id_seq');


--
-- Name: notification_settings id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE notification_settings ALTER COLUMN id SET DEFAULT nextval('notification_settings_id_seq');


--
-- Name: notifications id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE notifications ALTER COLUMN id SET DEFAULT nextval('notifications_id_seq');


--
-- Name: packaging_components id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_components ALTER COLUMN id SET DEFAULT nextval('packaging_components_id_seq');


--
-- Name: packaging_layers id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_layers ALTER COLUMN id SET DEFAULT nextval('packaging_layers_id_seq');


--
-- Name: packaging_method_images id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_images ALTER COLUMN id SET DEFAULT nextval('packaging_method_images_id_seq');


--
-- Name: packaging_method_template_steps id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_template_steps ALTER COLUMN id SET DEFAULT nextval('packaging_method_template_steps_id_seq');


--
-- Name: packaging_method_templates id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_templates ALTER COLUMN id SET DEFAULT nextval('packaging_method_templates_id_seq');


--
-- Name: packaging_spec_bom_items id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_bom_items ALTER COLUMN id SET DEFAULT nextval('packaging_spec_bom_items_id_seq');


--
-- Name: packaging_spec_components id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_components ALTER COLUMN id SET DEFAULT nextval('packaging_spec_components_id_seq');


--
-- Name: packaging_spec_revisions id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_revisions ALTER COLUMN id SET DEFAULT nextval('packaging_spec_revisions_id_seq');


--
-- Name: packaging_specifications id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE packaging_specifications ALTER COLUMN id SET DEFAULT nextval('packaging_specifications_id_seq');


--
-- Name: page_guides id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE page_guides ALTER COLUMN id SET DEFAULT nextval('page_guides_id_seq');


--
-- Name: password_reset_tokens id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE password_reset_tokens ALTER COLUMN id SET DEFAULT nextval('password_reset_tokens_id_seq');


--
-- Name: product_components id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE product_components ALTER COLUMN id SET DEFAULT nextval('product_components_id_seq');


--
-- Name: product_history id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE product_history ALTER COLUMN id SET DEFAULT nextval('product_history_id_seq');


--
-- Name: product_ingredients id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE product_ingredients ALTER COLUMN id SET DEFAULT nextval('product_ingredients_id_seq');


--
-- Name: product_test_reports id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE product_test_reports ALTER COLUMN id SET DEFAULT nextval('product_test_reports_id_seq');


--
-- Name: production_audit id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE production_audit ALTER COLUMN id SET DEFAULT nextval('production_audit_id_seq');


--
-- Name: production_audit_history id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE production_audit_history ALTER COLUMN id SET DEFAULT nextval('production_audit_history_id_seq');


--
-- Name: products id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE products ALTER COLUMN id SET DEFAULT nextval('products_id_seq');


--
-- Name: quality_reports id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE quality_reports ALTER COLUMN id SET DEFAULT nextval('quality_reports_id_seq');


--
-- Name: regulatory_ingredients id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE regulatory_ingredients ALTER COLUMN id SET DEFAULT nextval('regulatory_ingredients_id_seq');


--
-- Name: roles id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE roles ALTER COLUMN id SET DEFAULT nextval('roles_id_seq');


--
-- Name: sales_channels id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE sales_channels ALTER COLUMN id SET DEFAULT nextval('sales_channels_id_seq');


--
-- Name: screen_form_field id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE screen_form_field ALTER COLUMN id SET DEFAULT nextval('screen_form_field_id_seq');


--
-- Name: screen_grid_column id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_column ALTER COLUMN id SET DEFAULT nextval('screen_grid_column_id_seq');


--
-- Name: screen_grid_user_view id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_user_view ALTER COLUMN id SET DEFAULT nextval('screen_grid_user_view_id_seq');


--
-- Name: screen_search_field id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE screen_search_field ALTER COLUMN id SET DEFAULT nextval('screen_search_field_id_seq');


--
-- Name: screen_sub_page id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE screen_sub_page ALTER COLUMN id SET DEFAULT nextval('screen_sub_page_id_seq');


--
-- Name: search_field_catalog id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE search_field_catalog ALTER COLUMN id SET DEFAULT nextval('search_field_catalog_id_seq');


--
-- Name: space_ratio_check_logs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE space_ratio_check_logs ALTER COLUMN id SET DEFAULT nextval('space_ratio_check_logs_id_seq');


--
-- Name: system_page_guides id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE system_page_guides ALTER COLUMN id SET DEFAULT nextval('system_page_guides_id_seq');


--
-- Name: users id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE users ALTER COLUMN id SET DEFAULT nextval('users_id_seq');


--
-- Name: widget_catalog id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE widget_catalog ALTER COLUMN id SET DEFAULT nextval('widget_catalog_id_seq');


--
-- Name: wms_inbound id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE wms_inbound ALTER COLUMN id SET DEFAULT nextval('wms_inbound_id_seq');


--
-- Name: wms_inbound_history id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE wms_inbound_history ALTER COLUMN id SET DEFAULT nextval('wms_inbound_history_id_seq');


--
-- Name: access_logs access_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE access_logs
    ADD CONSTRAINT access_logs_pkey PRIMARY KEY (id);


--
-- Name: announcement_categories announcement_categories_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE announcement_categories
    ADD CONSTRAINT announcement_categories_name_key UNIQUE (name);


--
-- Name: announcement_categories announcement_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE announcement_categories
    ADD CONSTRAINT announcement_categories_pkey PRIMARY KEY (id);


--
-- Name: announcements announcements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE announcements
    ADD CONSTRAINT announcements_pkey PRIMARY KEY (id);


--
-- Name: approval_doc_types approval_doc_types_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_doc_types
    ADD CONSTRAINT approval_doc_types_code_key UNIQUE (code);


--
-- Name: approval_doc_types approval_doc_types_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_doc_types
    ADD CONSTRAINT approval_doc_types_pkey PRIMARY KEY (id);


--
-- Name: approval_document_reads approval_document_reads_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_document_reads
    ADD CONSTRAINT approval_document_reads_pkey PRIMARY KEY (id);


--
-- Name: approval_documents approval_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_documents
    ADD CONSTRAINT approval_documents_pkey PRIMARY KEY (id);


--
-- Name: approval_history_logs approval_history_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_history_logs
    ADD CONSTRAINT approval_history_logs_pkey PRIMARY KEY (id);


--
-- Name: approval_step_instances approval_step_instances_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_step_instances
    ADD CONSTRAINT approval_step_instances_pkey PRIMARY KEY (id);


--
-- Name: approval_template_steps approval_template_steps_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_template_steps
    ADD CONSTRAINT approval_template_steps_pkey PRIMARY KEY (id);


--
-- Name: approval_templates approval_templates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_templates
    ADD CONSTRAINT approval_templates_pkey PRIMARY KEY (id);


--
-- Name: audit_checklists audit_checklists_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_checklists
    ADD CONSTRAINT audit_checklists_pkey PRIMARY KEY (id);


--
-- Name: audit_findings audit_findings_finding_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_findings
    ADD CONSTRAINT audit_findings_finding_number_key UNIQUE (finding_number);


--
-- Name: audit_findings audit_findings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_findings
    ADD CONSTRAINT audit_findings_pkey PRIMARY KEY (id);


--
-- Name: audit_logs_archive audit_logs_archive_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_logs_archive
    ADD CONSTRAINT audit_logs_archive_pkey PRIMARY KEY (id);


--
-- Name: audit_logs audit_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (id);


--
-- Name: audit_template_groups audit_template_groups_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_template_groups
    ADD CONSTRAINT audit_template_groups_pkey PRIMARY KEY (id);


--
-- Name: audit_template_items audit_template_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_template_items
    ADD CONSTRAINT audit_template_items_pkey PRIMARY KEY (id);


--
-- Name: audit_templates audit_templates_classification_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_templates
    ADD CONSTRAINT audit_templates_classification_name_key UNIQUE (classification_name);


--
-- Name: audit_templates audit_templates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_templates
    ADD CONSTRAINT audit_templates_pkey PRIMARY KEY (id);


--
-- Name: barcode_records barcode_records_barcode_value_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE barcode_records
    ADD CONSTRAINT barcode_records_barcode_value_key UNIQUE (barcode_value);


--
-- Name: barcode_records barcode_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE barcode_records
    ADD CONSTRAINT barcode_records_pkey PRIMARY KEY (id);


--
-- Name: bom_categories bom_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE bom_categories
    ADD CONSTRAINT bom_categories_pkey PRIMARY KEY (id);


--
-- Name: brands brands_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE brands
    ADD CONSTRAINT brands_name_key UNIQUE (name);


--
-- Name: brands brands_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE brands
    ADD CONSTRAINT brands_pkey PRIMARY KEY (id);


--
-- Name: bug_reports bug_reports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE bug_reports
    ADD CONSTRAINT bug_reports_pkey PRIMARY KEY (id);


--
-- Name: calibration_records calibration_records_calibration_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE calibration_records
    ADD CONSTRAINT calibration_records_calibration_number_key UNIQUE (calibration_number);


--
-- Name: calibration_records calibration_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE calibration_records
    ADD CONSTRAINT calibration_records_pkey PRIMARY KEY (id);


--
-- Name: capa_action_items capa_action_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE capa_action_items
    ADD CONSTRAINT capa_action_items_pkey PRIMARY KEY (id);


--
-- Name: capa_records capa_records_capa_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE capa_records
    ADD CONSTRAINT capa_records_capa_number_key UNIQUE (capa_number);


--
-- Name: capa_records capa_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE capa_records
    ADD CONSTRAINT capa_records_pkey PRIMARY KEY (id);


--
-- Name: change_action_items change_action_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE change_action_items
    ADD CONSTRAINT change_action_items_pkey PRIMARY KEY (id);


--
-- Name: change_requests change_requests_change_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE change_requests
    ADD CONSTRAINT change_requests_change_number_key UNIQUE (change_number);


--
-- Name: change_requests change_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE change_requests
    ADD CONSTRAINT change_requests_pkey PRIMARY KEY (id);


--
-- Name: channel_note_categories channel_note_categories_category_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE channel_note_categories
    ADD CONSTRAINT channel_note_categories_category_key_key UNIQUE (category_key);


--
-- Name: channel_note_categories channel_note_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE channel_note_categories
    ADD CONSTRAINT channel_note_categories_pkey PRIMARY KEY (id);


--
-- Name: channel_special_notes channel_special_notes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE channel_special_notes
    ADD CONSTRAINT channel_special_notes_pkey PRIMARY KEY (id);


--
-- Name: channel_sticker_images channel_sticker_images_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE channel_sticker_images
    ADD CONSTRAINT channel_sticker_images_pkey PRIMARY KEY (id);


--
-- Name: claim_history claim_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE claim_history
    ADD CONSTRAINT claim_history_pkey PRIMARY KEY (id);


--
-- Name: claim_photos claim_photos_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE claim_photos
    ADD CONSTRAINT claim_photos_pkey PRIMARY KEY (id);


--
-- Name: claims claims_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE claims
    ADD CONSTRAINT claims_pkey PRIMARY KEY (id);


--
-- Name: coa_request_logs coa_request_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE coa_request_logs
    ADD CONSTRAINT coa_request_logs_pkey PRIMARY KEY (id);


--
-- Name: complaint_action_items complaint_action_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE complaint_action_items
    ADD CONSTRAINT complaint_action_items_pkey PRIMARY KEY (id);


--
-- Name: complaint_safety_evaluations complaint_safety_evaluations_evaluation_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE complaint_safety_evaluations
    ADD CONSTRAINT complaint_safety_evaluations_evaluation_number_key UNIQUE (evaluation_number);


--
-- Name: complaint_safety_evaluations complaint_safety_evaluations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE complaint_safety_evaluations
    ADD CONSTRAINT complaint_safety_evaluations_pkey PRIMARY KEY (id);


--
-- Name: controlled_documents controlled_documents_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE controlled_documents
    ADD CONSTRAINT controlled_documents_pkey PRIMARY KEY (id);


--
-- Name: csv_defect_records csv_defect_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_defect_records
    ADD CONSTRAINT csv_defect_records_pkey PRIMARY KEY (id);


--
-- Name: csv_go_live_approvals csv_go_live_approvals_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_go_live_approvals
    ADD CONSTRAINT csv_go_live_approvals_pkey PRIMARY KEY (id);


--
-- Name: csv_go_live_approvals csv_go_live_approvals_project_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_go_live_approvals
    ADD CONSTRAINT csv_go_live_approvals_project_id_key UNIQUE (project_id);


--
-- Name: csv_test_protocols csv_test_protocols_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_test_protocols
    ADD CONSTRAINT csv_test_protocols_pkey PRIMARY KEY (id);


--
-- Name: csv_validation_projects csv_validation_projects_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_validation_projects
    ADD CONSTRAINT csv_validation_projects_pkey PRIMARY KEY (id);


--
-- Name: csv_validation_projects csv_validation_projects_project_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_validation_projects
    ADD CONSTRAINT csv_validation_projects_project_code_key UNIQUE (project_code);


--
-- Name: custom_document_types custom_document_types_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE custom_document_types
    ADD CONSTRAINT custom_document_types_pkey PRIMARY KEY (id);


--
-- Name: dashboard_layouts dashboard_layouts_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dashboard_layouts
    ADD CONSTRAINT dashboard_layouts_name_key UNIQUE (name);


--
-- Name: dashboard_layouts dashboard_layouts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dashboard_layouts
    ADD CONSTRAINT dashboard_layouts_pkey PRIMARY KEY (id);


--
-- Name: dashboard_widget dashboard_widget_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dashboard_widget
    ADD CONSTRAINT dashboard_widget_pkey PRIMARY KEY (id);


--
-- Name: department_roles department_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE department_roles
    ADD CONSTRAINT department_roles_pkey PRIMARY KEY (id);


--
-- Name: departments departments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE departments
    ADD CONSTRAINT departments_pkey PRIMARY KEY (id);


--
-- Name: design_control_items design_control_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE design_control_items
    ADD CONSTRAINT design_control_items_pkey PRIMARY KEY (id);


--
-- Name: design_projects design_projects_dhf_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE design_projects
    ADD CONSTRAINT design_projects_dhf_number_key UNIQUE (dhf_number);


--
-- Name: design_projects design_projects_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE design_projects
    ADD CONSTRAINT design_projects_pkey PRIMARY KEY (id);


--
-- Name: design_projects design_projects_project_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE design_projects
    ADD CONSTRAINT design_projects_project_code_key UNIQUE (project_code);


--
-- Name: design_review_records design_review_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE design_review_records
    ADD CONSTRAINT design_review_records_pkey PRIMARY KEY (id);


--
-- Name: document_request_logs document_request_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_request_logs
    ADD CONSTRAINT document_request_logs_pkey PRIMARY KEY (id);


--
-- Name: document_request_logs document_request_logs_upload_token_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_request_logs
    ADD CONSTRAINT document_request_logs_upload_token_key UNIQUE (upload_token);


--
-- Name: document_requirement_histories document_requirement_histories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_requirement_histories
    ADD CONSTRAINT document_requirement_histories_pkey PRIMARY KEY (id);


--
-- Name: document_requirements document_requirements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_requirements
    ADD CONSTRAINT document_requirements_pkey PRIMARY KEY (id);


--
-- Name: dynamic_attachment dynamic_attachment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_attachment
    ADD CONSTRAINT dynamic_attachment_pkey PRIMARY KEY (id);


--
-- Name: dynamic_dashboard dynamic_dashboard_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_dashboard
    ADD CONSTRAINT dynamic_dashboard_pkey PRIMARY KEY (id);


--
-- Name: dynamic_menu dynamic_menu_menu_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu
    ADD CONSTRAINT dynamic_menu_menu_code_key UNIQUE (menu_code);


--
-- Name: dynamic_menu_permission dynamic_menu_permission_menu_id_role_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu_permission
    ADD CONSTRAINT dynamic_menu_permission_menu_id_role_id_key UNIQUE (menu_id, role_id);


--
-- Name: dynamic_menu_permission dynamic_menu_permission_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu_permission
    ADD CONSTRAINT dynamic_menu_permission_pkey PRIMARY KEY (id);


--
-- Name: dynamic_menu dynamic_menu_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu
    ADD CONSTRAINT dynamic_menu_pkey PRIMARY KEY (id);


--
-- Name: dynamic_screen dynamic_screen_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_screen
    ADD CONSTRAINT dynamic_screen_pkey PRIMARY KEY (id);


--
-- Name: dynamic_screen dynamic_screen_screen_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_screen
    ADD CONSTRAINT dynamic_screen_screen_code_key UNIQUE (screen_code);


--
-- Name: electronic_signatures electronic_signatures_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE electronic_signatures
    ADD CONSTRAINT electronic_signatures_pkey PRIMARY KEY (id);


--
-- Name: electronic_signatures electronic_signatures_signature_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE electronic_signatures
    ADD CONSTRAINT electronic_signatures_signature_number_key UNIQUE (signature_number);


--
-- Name: environmental_monitorings environmental_monitorings_monitoring_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE environmental_monitorings
    ADD CONSTRAINT environmental_monitorings_monitoring_number_key UNIQUE (monitoring_number);


--
-- Name: environmental_monitorings environmental_monitorings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE environmental_monitorings
    ADD CONSTRAINT environmental_monitorings_pkey PRIMARY KEY (id);


--
-- Name: equipments equipments_equipment_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE equipments
    ADD CONSTRAINT equipments_equipment_code_key UNIQUE (equipment_code);


--
-- Name: equipments equipments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE equipments
    ADD CONSTRAINT equipments_pkey PRIMARY KEY (id);


--
-- Name: external_integration_logs external_integration_logs_log_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE external_integration_logs
    ADD CONSTRAINT external_integration_logs_log_number_key UNIQUE (log_number);


--
-- Name: external_integration_logs external_integration_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE external_integration_logs
    ADD CONSTRAINT external_integration_logs_pkey PRIMARY KEY (id);


--
-- Name: ingredient_limit_details ingredient_limit_details_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ingredient_limit_details
    ADD CONSTRAINT ingredient_limit_details_pkey PRIMARY KEY (id);


--
-- Name: ingredient_precaution_rules ingredient_precaution_rules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ingredient_precaution_rules
    ADD CONSTRAINT ingredient_precaution_rules_pkey PRIMARY KEY (id);


--
-- Name: ingredient_regulation_histories ingredient_regulation_histories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ingredient_regulation_histories
    ADD CONSTRAINT ingredient_regulation_histories_pkey PRIMARY KEY (id);


--
-- Name: internal_audits internal_audits_audit_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE internal_audits
    ADD CONSTRAINT internal_audits_audit_number_key UNIQUE (audit_number);


--
-- Name: internal_audits internal_audits_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE internal_audits
    ADD CONSTRAINT internal_audits_pkey PRIMARY KEY (id);


--
-- Name: mail_categories mail_categories_category_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE mail_categories
    ADD CONSTRAINT mail_categories_category_code_key UNIQUE (category_code);


--
-- Name: mail_categories mail_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE mail_categories
    ADD CONSTRAINT mail_categories_pkey PRIMARY KEY (id);


--
-- Name: mail_dispatch_histories mail_dispatch_histories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE mail_dispatch_histories
    ADD CONSTRAINT mail_dispatch_histories_pkey PRIMARY KEY (id);


--
-- Name: mail_templates mail_templates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE mail_templates
    ADD CONSTRAINT mail_templates_pkey PRIMARY KEY (id);


--
-- Name: mail_templates mail_templates_template_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE mail_templates
    ADD CONSTRAINT mail_templates_template_code_key UNIQUE (template_code);


--
-- Name: maintenance_records maintenance_records_maintenance_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE maintenance_records
    ADD CONSTRAINT maintenance_records_maintenance_number_key UNIQUE (maintenance_number);


--
-- Name: maintenance_records maintenance_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE maintenance_records
    ADD CONSTRAINT maintenance_records_pkey PRIMARY KEY (id);


--
-- Name: management_reviews management_reviews_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE management_reviews
    ADD CONSTRAINT management_reviews_pkey PRIMARY KEY (id);


--
-- Name: management_reviews management_reviews_review_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE management_reviews
    ADD CONSTRAINT management_reviews_review_number_key UNIQUE (review_number);


--
-- Name: manufacturer_audit_group_results manufacturer_audit_group_results_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_group_results
    ADD CONSTRAINT manufacturer_audit_group_results_pkey PRIMARY KEY (id);


--
-- Name: manufacturer_audit_history manufacturer_audit_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_history
    ADD CONSTRAINT manufacturer_audit_history_pkey PRIMARY KEY (id);


--
-- Name: manufacturer_audit_results manufacturer_audit_results_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_results
    ADD CONSTRAINT manufacturer_audit_results_pkey PRIMARY KEY (id);


--
-- Name: manufacturer_audits manufacturer_audits_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audits
    ADD CONSTRAINT manufacturer_audits_pkey PRIMARY KEY (id);


--
-- Name: manufacturer_categories manufacturer_categories_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_categories
    ADD CONSTRAINT manufacturer_categories_name_key UNIQUE (name);


--
-- Name: manufacturer_categories manufacturer_categories_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_categories
    ADD CONSTRAINT manufacturer_categories_pkey PRIMARY KEY (id);


--
-- Name: manufacturer_files manufacturer_files_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_files
    ADD CONSTRAINT manufacturer_files_pkey PRIMARY KEY (id);


--
-- Name: manufacturer_invite_tokens manufacturer_invite_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_invite_tokens
    ADD CONSTRAINT manufacturer_invite_tokens_pkey PRIMARY KEY (id);


--
-- Name: manufacturer_invite_tokens manufacturer_invite_tokens_token_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_invite_tokens
    ADD CONSTRAINT manufacturer_invite_tokens_token_key UNIQUE (token);


--
-- Name: manufacturers manufacturers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturers
    ADD CONSTRAINT manufacturers_pkey PRIMARY KEY (id);


--
-- Name: master_data_source master_data_source_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE master_data_source
    ADD CONSTRAINT master_data_source_pkey PRIMARY KEY (id);


--
-- Name: master_data_source master_data_source_source_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE master_data_source
    ADD CONSTRAINT master_data_source_source_key_key UNIQUE (source_key);


--
-- Name: master_packaging_material_layers master_packaging_material_layers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE master_packaging_material_layers
    ADD CONSTRAINT master_packaging_material_layers_pkey PRIMARY KEY (id);


--
-- Name: master_packaging_materials master_packaging_materials_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE master_packaging_materials
    ADD CONSTRAINT master_packaging_materials_pkey PRIMARY KEY (id);


--
-- Name: medical_device_products medical_device_products_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE medical_device_products
    ADD CONSTRAINT medical_device_products_pkey PRIMARY KEY (id);


--
-- Name: ncr_action_items ncr_action_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ncr_action_items
    ADD CONSTRAINT ncr_action_items_pkey PRIMARY KEY (id);


--
-- Name: ncr_reports ncr_reports_ncr_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ncr_reports
    ADD CONSTRAINT ncr_reports_ncr_number_key UNIQUE (ncr_number);


--
-- Name: ncr_reports ncr_reports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ncr_reports
    ADD CONSTRAINT ncr_reports_pkey PRIMARY KEY (id);


--
-- Name: notification_rules notification_rules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE notification_rules
    ADD CONSTRAINT notification_rules_pkey PRIMARY KEY (id);


--
-- Name: notification_settings notification_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE notification_settings
    ADD CONSTRAINT notification_settings_pkey PRIMARY KEY (id);


--
-- Name: notifications notifications_notification_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE notifications
    ADD CONSTRAINT notifications_notification_number_key UNIQUE (notification_number);


--
-- Name: notifications notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);


--
-- Name: official_record_policies official_record_policies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE official_record_policies
    ADD CONSTRAINT official_record_policies_pkey PRIMARY KEY (id);


--
-- Name: official_record_policies official_record_policies_policy_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE official_record_policies
    ADD CONSTRAINT official_record_policies_policy_code_key UNIQUE (policy_code);


--
-- Name: packaging_components packaging_components_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_components
    ADD CONSTRAINT packaging_components_pkey PRIMARY KEY (id);


--
-- Name: packaging_layers packaging_layers_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_layers
    ADD CONSTRAINT packaging_layers_pkey PRIMARY KEY (id);


--
-- Name: packaging_method_images packaging_method_images_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_images
    ADD CONSTRAINT packaging_method_images_pkey PRIMARY KEY (id);


--
-- Name: packaging_method_template_steps packaging_method_template_steps_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_template_steps
    ADD CONSTRAINT packaging_method_template_steps_pkey PRIMARY KEY (id);


--
-- Name: packaging_method_templates packaging_method_templates_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_templates
    ADD CONSTRAINT packaging_method_templates_pkey PRIMARY KEY (id);


--
-- Name: packaging_method_templates packaging_method_templates_product_type_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_templates
    ADD CONSTRAINT packaging_method_templates_product_type_key UNIQUE (product_type);


--
-- Name: packaging_space_rules packaging_space_rules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_space_rules
    ADD CONSTRAINT packaging_space_rules_pkey PRIMARY KEY (id);


--
-- Name: packaging_space_rules packaging_space_rules_rule_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_space_rules
    ADD CONSTRAINT packaging_space_rules_rule_key_key UNIQUE (rule_key);


--
-- Name: packaging_spec_bom_items packaging_spec_bom_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_bom_items
    ADD CONSTRAINT packaging_spec_bom_items_pkey PRIMARY KEY (id);


--
-- Name: packaging_spec_components packaging_spec_components_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_components
    ADD CONSTRAINT packaging_spec_components_pkey PRIMARY KEY (id);


--
-- Name: packaging_spec_revisions packaging_spec_revisions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_revisions
    ADD CONSTRAINT packaging_spec_revisions_pkey PRIMARY KEY (id);


--
-- Name: packaging_specifications packaging_specifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_specifications
    ADD CONSTRAINT packaging_specifications_pkey PRIMARY KEY (id);


--
-- Name: page_guides page_guides_page_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE page_guides
    ADD CONSTRAINT page_guides_page_key_key UNIQUE (page_key);


--
-- Name: page_guides page_guides_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE page_guides
    ADD CONSTRAINT page_guides_pkey PRIMARY KEY (id);


--
-- Name: part11_assessment_items part11_assessment_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE part11_assessment_items
    ADD CONSTRAINT part11_assessment_items_pkey PRIMARY KEY (id);


--
-- Name: password_reset_tokens password_reset_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id);


--
-- Name: password_reset_tokens password_reset_tokens_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_token_hash_key UNIQUE (token_hash);


--
-- Name: product_components product_components_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_components
    ADD CONSTRAINT product_components_pkey PRIMARY KEY (id);


--
-- Name: product_history product_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_history
    ADD CONSTRAINT product_history_pkey PRIMARY KEY (id);


--
-- Name: product_ingredients product_ingredients_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_ingredients
    ADD CONSTRAINT product_ingredients_pkey PRIMARY KEY (id);


--
-- Name: product_recalls product_recalls_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_recalls
    ADD CONSTRAINT product_recalls_pkey PRIMARY KEY (id);


--
-- Name: product_recalls product_recalls_recall_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_recalls
    ADD CONSTRAINT product_recalls_recall_number_key UNIQUE (recall_number);


--
-- Name: product_sales_channels product_sales_channels_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_sales_channels
    ADD CONSTRAINT product_sales_channels_pkey PRIMARY KEY (product_id, channel_id);


--
-- Name: product_test_reports product_test_reports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_test_reports
    ADD CONSTRAINT product_test_reports_pkey PRIMARY KEY (id);


--
-- Name: production_audit_history production_audit_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE production_audit_history
    ADD CONSTRAINT production_audit_history_pkey PRIMARY KEY (id);


--
-- Name: production_audit production_audit_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE production_audit
    ADD CONSTRAINT production_audit_pkey PRIMARY KEY (id);


--
-- Name: products products_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE products
    ADD CONSTRAINT products_pkey PRIMARY KEY (id);


--
-- Name: quality_agreements quality_agreements_agreement_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE quality_agreements
    ADD CONSTRAINT quality_agreements_agreement_number_key UNIQUE (agreement_number);


--
-- Name: quality_agreements quality_agreements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE quality_agreements
    ADD CONSTRAINT quality_agreements_pkey PRIMARY KEY (id);


--
-- Name: quality_reports quality_reports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE quality_reports
    ADD CONSTRAINT quality_reports_pkey PRIMARY KEY (id);


--
-- Name: regulatory_ingredients regulatory_ingredients_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE regulatory_ingredients
    ADD CONSTRAINT regulatory_ingredients_pkey PRIMARY KEY (id);


--
-- Name: risk_assessments risk_assessments_assessment_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE risk_assessments
    ADD CONSTRAINT risk_assessments_assessment_no_key UNIQUE (assessment_no);


--
-- Name: risk_assessments risk_assessments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE risk_assessments
    ADD CONSTRAINT risk_assessments_pkey PRIMARY KEY (id);


--
-- Name: risk_hazard_items risk_hazard_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE risk_hazard_items
    ADD CONSTRAINT risk_hazard_items_pkey PRIMARY KEY (id);


--
-- Name: roles roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE roles
    ADD CONSTRAINT roles_pkey PRIMARY KEY (id);


--
-- Name: roles roles_role_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE roles
    ADD CONSTRAINT roles_role_key_key UNIQUE (role_key);


--
-- Name: sales_channels sales_channels_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE sales_channels
    ADD CONSTRAINT sales_channels_name_key UNIQUE (name);


--
-- Name: sales_channels sales_channels_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE sales_channels
    ADD CONSTRAINT sales_channels_pkey PRIMARY KEY (id);


--
-- Name: screen_form_field screen_form_field_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_form_field
    ADD CONSTRAINT screen_form_field_pkey PRIMARY KEY (id);


--
-- Name: screen_grid_column screen_grid_column_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_column
    ADD CONSTRAINT screen_grid_column_pkey PRIMARY KEY (id);


--
-- Name: screen_grid_user_view screen_grid_user_view_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_user_view
    ADD CONSTRAINT screen_grid_user_view_pkey PRIMARY KEY (id);


--
-- Name: screen_grid_user_view screen_grid_user_view_screen_id_user_id_column_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_user_view
    ADD CONSTRAINT screen_grid_user_view_screen_id_user_id_column_id_key UNIQUE (screen_id, user_id, column_id);


--
-- Name: screen_search_field screen_search_field_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_search_field
    ADD CONSTRAINT screen_search_field_pkey PRIMARY KEY (id);


--
-- Name: screen_sub_page screen_sub_page_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_sub_page
    ADD CONSTRAINT screen_sub_page_pkey PRIMARY KEY (id);


--
-- Name: search_field_catalog search_field_catalog_catalog_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE search_field_catalog
    ADD CONSTRAINT search_field_catalog_catalog_key_key UNIQUE (catalog_key);


--
-- Name: search_field_catalog search_field_catalog_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE search_field_catalog
    ADD CONSTRAINT search_field_catalog_pkey PRIMARY KEY (id);


--
-- Name: space_ratio_check_logs space_ratio_check_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE space_ratio_check_logs
    ADD CONSTRAINT space_ratio_check_logs_pkey PRIMARY KEY (id);


--
-- Name: spring_session_attributes spring_session_attributes_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE spring_session_attributes
    ADD CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name);


--
-- Name: spring_session spring_session_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE spring_session
    ADD CONSTRAINT spring_session_pk PRIMARY KEY (primary_id);


--
-- Name: stored_files stored_files_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE stored_files
    ADD CONSTRAINT stored_files_pkey PRIMARY KEY (file_path);


--
-- Name: supplier_evaluations supplier_evaluations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE supplier_evaluations
    ADD CONSTRAINT supplier_evaluations_pkey PRIMARY KEY (id);


--
-- Name: supplier_qualifications supplier_qualifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE supplier_qualifications
    ADD CONSTRAINT supplier_qualifications_pkey PRIMARY KEY (id);


--
-- Name: supplier_qualifications supplier_qualifications_supplier_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE supplier_qualifications
    ADD CONSTRAINT supplier_qualifications_supplier_code_key UNIQUE (supplier_code);


--
-- Name: system_page_guides system_page_guides_page_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE system_page_guides
    ADD CONSTRAINT system_page_guides_page_key_key UNIQUE (page_key);


--
-- Name: system_page_guides system_page_guides_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE system_page_guides
    ADD CONSTRAINT system_page_guides_pkey PRIMARY KEY (id);


--
-- Name: system_settings system_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE system_settings
    ADD CONSTRAINT system_settings_pkey PRIMARY KEY (setting_key);


--
-- Name: traceability_batches traceability_batches_batch_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE traceability_batches
    ADD CONSTRAINT traceability_batches_batch_number_key UNIQUE (batch_number);


--
-- Name: traceability_batches traceability_batches_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE traceability_batches
    ADD CONSTRAINT traceability_batches_pkey PRIMARY KEY (id);


--
-- Name: traceability_links traceability_links_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE traceability_links
    ADD CONSTRAINT traceability_links_pkey PRIMARY KEY (id);


--
-- Name: training_courses training_courses_course_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE training_courses
    ADD CONSTRAINT training_courses_course_code_key UNIQUE (course_code);


--
-- Name: training_courses training_courses_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE training_courses
    ADD CONSTRAINT training_courses_pkey PRIMARY KEY (id);


--
-- Name: training_records training_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE training_records
    ADD CONSTRAINT training_records_pkey PRIMARY KEY (id);


--
-- Name: training_records training_records_record_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE training_records
    ADD CONSTRAINT training_records_record_no_key UNIQUE (record_no);


--
-- Name: approval_document_reads uk_approval_doc_user_read; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_document_reads
    ADD CONSTRAINT uk_approval_doc_user_read UNIQUE (document_id, user_id);


--
-- Name: channel_special_notes uk_csn_channel_category; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE channel_special_notes
    ADD CONSTRAINT uk_csn_channel_category UNIQUE (channel_id, category_id);


--
-- Name: departments uq_departments_company_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE departments
    ADD CONSTRAINT uq_departments_company_code UNIQUE (company_name, code);


--
-- Name: medical_device_products uq_mdp_item_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE medical_device_products
    ADD CONSTRAINT uq_mdp_item_code UNIQUE (item_code);


--
-- Name: user_qualifications user_qualifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE user_qualifications
    ADD CONSTRAINT user_qualifications_pkey PRIMARY KEY (id);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: users users_username_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE users
    ADD CONSTRAINT users_username_key UNIQUE (username);


--
-- Name: vigilance_reports vigilance_reports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE vigilance_reports
    ADD CONSTRAINT vigilance_reports_pkey PRIMARY KEY (id);


--
-- Name: vigilance_reports vigilance_reports_report_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE vigilance_reports
    ADD CONSTRAINT vigilance_reports_report_number_key UNIQUE (report_number);


--
-- Name: widget_catalog widget_catalog_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE widget_catalog
    ADD CONSTRAINT widget_catalog_pkey PRIMARY KEY (id);


--
-- Name: wms_inbound_history wms_inbound_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE wms_inbound_history
    ADD CONSTRAINT wms_inbound_history_pkey PRIMARY KEY (id);


--
-- Name: wms_inbound wms_inbound_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE wms_inbound
    ADD CONSTRAINT wms_inbound_pkey PRIMARY KEY (id);


--
-- Name: idx_access_logs_created_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_access_logs_created_at ON access_logs (created_at DESC);


--
-- Name: idx_access_logs_user_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_access_logs_user_created ON access_logs (username, created_at DESC);


--
-- Name: idx_active_products; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_active_products ON products (id);


--
-- Name: idx_announcements_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcements_number ON announcements (announcement_number);


--
-- Name: idx_announcements_title; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_announcements_title ON announcements (title);


--
-- Name: idx_approval_doc_reads_doc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_doc_reads_doc ON approval_document_reads (document_id);


--
-- Name: idx_approval_doc_reads_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_doc_reads_user ON approval_document_reads (user_id);


--
-- Name: idx_approval_docs_doc_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_docs_doc_type ON approval_documents (doc_type_id);


--
-- Name: idx_approval_docs_ref_type_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_docs_ref_type_id ON approval_documents (reference_type, reference_id);


--
-- Name: idx_approval_docs_source_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_docs_source_status ON approval_documents (source_record_id, status);


--
-- Name: idx_approval_docs_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_docs_status ON approval_documents (status);


--
-- Name: idx_approval_docs_submitted_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_docs_submitted_by ON approval_documents (submitted_by);


--
-- Name: idx_approval_docs_type_source; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_docs_type_source ON approval_documents (doc_type_id, source_record_id);


--
-- Name: idx_approval_history_doc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_history_doc ON approval_history_logs (document_id);


--
-- Name: idx_approval_status_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_status_created ON approval_documents (status, created_at DESC);


--
-- Name: idx_approval_step_doc_order; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_step_doc_order ON approval_step_instances (document_id, step_order);


--
-- Name: idx_approval_step_inst_assignee; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_step_inst_assignee ON approval_step_instances (assignee_user_id, status);


--
-- Name: idx_approval_step_inst_doc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_step_inst_doc ON approval_step_instances (document_id);


--
-- Name: idx_approval_submitted_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_approval_submitted_status ON approval_documents (submitted_by, status);


--
-- Name: idx_audit_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_entity ON audit_logs (entity_type, entity_id);


--
-- Name: idx_audit_finding_audit_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_finding_audit_id ON audit_findings (internal_audit_id);


--
-- Name: idx_audit_finding_capa; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_finding_capa ON audit_findings (capa_number);


--
-- Name: idx_audit_finding_classification; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_finding_classification ON audit_findings (classification);


--
-- Name: idx_audit_finding_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_finding_number ON audit_findings (finding_number);


--
-- Name: idx_audit_finding_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_finding_status ON audit_findings (status);


--
-- Name: idx_audit_history_audit_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_history_audit_id ON manufacturer_audit_history (audit_id);


--
-- Name: idx_audit_logs_modified_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_modified_at ON audit_logs (modified_at DESC);


--
-- Name: idx_audit_logs_modified_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_modified_user ON audit_logs (modified_at, modifier_username);


--
-- Name: idx_audit_modified_action; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_modified_action ON audit_logs (modified_at DESC);


--
-- Name: idx_barcode_batch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_barcode_batch ON barcode_records (batch_number);


--
-- Name: idx_barcode_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_barcode_status ON barcode_records (status);


--
-- Name: idx_barcode_val; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_barcode_val ON barcode_records (barcode_value);


--
-- Name: idx_bom_code_unique; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX idx_bom_code_unique ON master_packaging_materials (bom_code);


--
-- Name: idx_bom_items_master_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_bom_items_master_id ON packaging_spec_bom_items (master_material_id);


--
-- Name: idx_bom_items_spec_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_bom_items_spec_id ON packaging_spec_bom_items (packaging_spec_id);


--
-- Name: idx_bom_spec; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_bom_spec ON packaging_spec_bom_items (packaging_spec_id);


--
-- Name: idx_bug_reports_category_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_bug_reports_category_created ON bug_reports (error_category, created_at DESC);


--
-- Name: idx_bug_reports_dup_check; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_bug_reports_dup_check ON bug_reports (screen_name, error_category, created_at DESC);


--
-- Name: idx_cai_capa_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cai_capa_id ON capa_action_items (capa_id);


--
-- Name: idx_cai_change_request_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cai_change_request_id ON change_action_items (change_request_id);


--
-- Name: idx_cai_eval_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cai_eval_id ON complaint_action_items (evaluation_id);


--
-- Name: idx_cai_is_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cai_is_deleted ON change_action_items (is_deleted);


--
-- Name: idx_cai_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cai_status ON change_action_items (status);


--
-- Name: idx_cal_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_date ON calibration_records (calibration_date);


--
-- Name: idx_cal_equipment; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_equipment ON calibration_records (equipment_id);


--
-- Name: idx_cal_result; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cal_result ON calibration_records (result);


--
-- Name: idx_capa_assigned; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_assigned ON capa_records (assigned_to);


--
-- Name: idx_capa_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_category ON capa_records (category);


--
-- Name: idx_capa_eff_result; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_eff_result ON capa_records (effectiveness_result);


--
-- Name: idx_capa_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_number ON capa_records (capa_number);


--
-- Name: idx_capa_risk; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_risk ON capa_records (risk_level);


--
-- Name: idx_capa_source; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_source ON capa_records (source_type, source_id);


--
-- Name: idx_capa_source_num; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_source_num ON capa_records (source_number);


--
-- Name: idx_capa_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_status ON capa_records (status);


--
-- Name: idx_capa_status_target_completion; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_status_target_completion ON capa_records (status, target_completion_date DESC);


--
-- Name: idx_capa_target_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_capa_target_date ON capa_records (target_completion_date);


--
-- Name: idx_cd_doc_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cd_doc_no ON controlled_documents (doc_no);


--
-- Name: idx_cd_doc_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cd_doc_type ON controlled_documents (doc_type);


--
-- Name: idx_cd_parent_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cd_parent_id ON controlled_documents (parent_document_id);


--
-- Name: idx_cd_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cd_status ON controlled_documents (status);


--
-- Name: idx_cd_target_family; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cd_target_family ON controlled_documents (target_family);


--
-- Name: idx_cd_title; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cd_title ON controlled_documents (title);


--
-- Name: idx_checklist_audit_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_checklist_audit_id ON audit_checklists (internal_audit_id);


--
-- Name: idx_checklist_result; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_checklist_result ON audit_checklists (result);


--
-- Name: idx_claim_photos_claim_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claim_photos_claim_id ON claim_photos (claim_id);


--
-- Name: idx_claims_claim_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_claim_number ON claims (claim_number);


--
-- Name: idx_claims_item_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_item_code ON claims (item_code);


--
-- Name: idx_claims_lot_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_lot_number ON claims (lot_number);


--
-- Name: idx_claims_mfr_shared_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_mfr_shared_date ON claims (manufacturer, shared_with_manufacturer, receipt_date DESC);


--
-- Name: idx_claims_product_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_product_name ON claims (product_name);


--
-- Name: idx_claims_quality_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_quality_status ON claims (quality_status, receipt_date DESC);


--
-- Name: idx_claims_receipt_date_desc; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_receipt_date_desc ON claims (receipt_date DESC);


--
-- Name: idx_claims_receipt_mfr; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_claims_receipt_mfr ON claims (receipt_date DESC, manufacturer);


--
-- Name: idx_coa_req_inbound_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_coa_req_inbound_id ON coa_request_logs (inbound_id);


--
-- Name: idx_coa_req_manufacturer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_coa_req_manufacturer ON coa_request_logs (manufacturer);


--
-- Name: idx_coa_req_requested_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_coa_req_requested_at ON coa_request_logs (requested_at);


--
-- Name: idx_coa_req_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_coa_req_status ON coa_request_logs (status);


--
-- Name: idx_cr_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_category ON change_requests (category);


--
-- Name: idx_cr_change_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_change_number ON change_requests (change_number);


--
-- Name: idx_cr_design_project_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_design_project_id ON change_requests (design_project_id);


--
-- Name: idx_cr_dms_document_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_dms_document_id ON change_requests (dms_document_id);


--
-- Name: idx_cr_is_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_is_deleted ON change_requests (is_deleted);


--
-- Name: idx_cr_risk_assessment_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_risk_assessment_id ON change_requests (risk_assessment_id);


--
-- Name: idx_cr_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_status ON change_requests (status);


--
-- Name: idx_cr_status_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_status_created ON change_requests (status, created_at DESC);


--
-- Name: idx_cr_urgency; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_urgency ON change_requests (urgency);


--
-- Name: idx_cse_causality_grade; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_causality_grade ON complaint_safety_evaluations (causality_grade);


--
-- Name: idx_cse_claim_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_claim_id ON complaint_safety_evaluations (claim_id);


--
-- Name: idx_cse_eval_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_eval_number ON complaint_safety_evaluations (evaluation_number);


--
-- Name: idx_cse_is_lot_unknown; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_is_lot_unknown ON complaint_safety_evaluations (is_lot_unknown);


--
-- Name: idx_cse_is_serious; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_is_serious ON complaint_safety_evaluations (is_serious);


--
-- Name: idx_cse_item_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_item_code ON complaint_safety_evaluations (item_code);


--
-- Name: idx_cse_lot_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_lot_number ON complaint_safety_evaluations (lot_number);


--
-- Name: idx_cse_product_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_product_type ON complaint_safety_evaluations (product_type);


--
-- Name: idx_cse_reportability; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_reportability ON complaint_safety_evaluations (reportability_status);


--
-- Name: idx_cse_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_status ON complaint_safety_evaluations (evaluation_status);


--
-- Name: idx_cse_status_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cse_status_date ON complaint_safety_evaluations (evaluation_status, evaluation_date DESC);


--
-- Name: idx_csv_defect_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_defect_proj ON csv_defect_records (project_id);


--
-- Name: idx_csv_defect_severity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_defect_severity ON csv_defect_records (severity);


--
-- Name: idx_csv_defect_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_defect_status ON csv_defect_records (status);


--
-- Name: idx_csv_golive_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_golive_proj ON csv_go_live_approvals (project_id);


--
-- Name: idx_csv_golive_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_golive_status ON csv_go_live_approvals (final_approval_status);


--
-- Name: idx_csv_proj_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_proj_code ON csv_validation_projects (project_code);


--
-- Name: idx_csv_proj_gamp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_proj_gamp ON csv_validation_projects (gamp_category);


--
-- Name: idx_csv_proj_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_proj_status ON csv_validation_projects (project_status);


--
-- Name: idx_csv_proto_num; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_proto_num ON csv_test_protocols (protocol_number);


--
-- Name: idx_csv_proto_phase; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_proto_phase ON csv_test_protocols (test_phase);


--
-- Name: idx_csv_proto_proj; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_proto_proj ON csv_test_protocols (project_id);


--
-- Name: idx_csv_proto_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_csv_proto_status ON csv_test_protocols (result_status);


--
-- Name: idx_dashboard_widget_dashboard; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dashboard_widget_dashboard ON dashboard_widget (dashboard_id);


--
-- Name: idx_dci_is_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dci_is_deleted ON design_control_items (is_deleted);


--
-- Name: idx_dci_item_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dci_item_code ON design_control_items (item_code);


--
-- Name: idx_dci_item_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dci_item_type ON design_control_items (item_type);


--
-- Name: idx_dci_parent_input; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dci_parent_input ON design_control_items (parent_input_item_code);


--
-- Name: idx_dci_project_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dci_project_id ON design_control_items (project_id);


--
-- Name: idx_dci_risk_hazard; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dci_risk_hazard ON design_control_items (risk_hazard_code);


--
-- Name: idx_dci_ver_result; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dci_ver_result ON design_control_items (verification_result);


--
-- Name: idx_dept_roles_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dept_roles_active ON department_roles (department_id, role_code, is_active);


--
-- Name: idx_doc_req_custom_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_req_custom_type ON document_requirements (custom_document_type_id);


--
-- Name: idx_doc_req_log_requirement_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_req_log_requirement_id ON document_request_logs (requirement_id);


--
-- Name: idx_doc_req_manufacturer_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_req_manufacturer_id ON document_requirements (manufacturer_id);


--
-- Name: idx_doc_req_next_due_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_req_next_due_date ON document_requirements (next_due_date);


--
-- Name: idx_doc_req_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_req_product_id ON document_requirements (product_id);


--
-- Name: idx_doc_req_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_req_status ON document_requirements (status);


--
-- Name: idx_doc_req_status_next_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_doc_req_status_next_due ON document_requirements (status, next_due_date);


--
-- Name: idx_dp_current_phase; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dp_current_phase ON design_projects (current_phase);


--
-- Name: idx_dp_dhf_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dp_dhf_number ON design_projects (dhf_number);


--
-- Name: idx_dp_dhf_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dp_dhf_status ON design_projects (dhf_status);


--
-- Name: idx_dp_is_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dp_is_deleted ON design_projects (is_deleted);


--
-- Name: idx_dp_project_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dp_project_code ON design_projects (project_code);


--
-- Name: idx_dp_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dp_status ON design_projects (status);


--
-- Name: idx_drr_gate_decision; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_drr_gate_decision ON design_review_records (gate_decision);


--
-- Name: idx_drr_is_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_drr_is_deleted ON design_review_records (is_deleted);


--
-- Name: idx_drr_project_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_drr_project_id ON design_review_records (project_id);


--
-- Name: idx_drr_review_phase; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_drr_review_phase ON design_review_records (review_phase);


--
-- Name: idx_dynamic_attachment_record; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dynamic_attachment_record ON dynamic_attachment (screen_id, record_id);


--
-- Name: idx_dynamic_menu_parent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dynamic_menu_parent ON dynamic_menu (parent_id);


--
-- Name: idx_dynamic_menu_perm; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_dynamic_menu_perm ON dynamic_menu_permission (menu_id, role_id);


--
-- Name: idx_env_area; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_env_area ON environmental_monitorings (area);


--
-- Name: idx_env_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_env_date ON environmental_monitorings (monitoring_date);


--
-- Name: idx_env_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_env_status ON environmental_monitorings (status);


--
-- Name: idx_eq_cal_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_eq_cal_due ON equipments (next_calibration_due_date);


--
-- Name: idx_eq_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_eq_category ON equipments (category);


--
-- Name: idx_eq_pm_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_eq_pm_due ON equipments (next_pm_due_date);


--
-- Name: idx_eq_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_eq_status ON equipments (status);


--
-- Name: idx_esign_doc_target; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_esign_doc_target ON electronic_signatures (document_type, target_id);


--
-- Name: idx_esign_meaning; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_esign_meaning ON electronic_signatures (signature_meaning);


--
-- Name: idx_esign_signed_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_esign_signed_at ON electronic_signatures (signed_at);


--
-- Name: idx_esign_signer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_esign_signer ON electronic_signatures (signer_username);


--
-- Name: idx_ext_integration_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ext_integration_created ON external_integration_logs (created_at DESC);


--
-- Name: idx_ext_log_batch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ext_log_batch ON external_integration_logs (target_batch_number);


--
-- Name: idx_ext_log_num; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ext_log_num ON external_integration_logs (log_number);


--
-- Name: idx_ext_log_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ext_log_status ON external_integration_logs (status);


--
-- Name: idx_ext_log_system; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ext_log_system ON external_integration_logs (system_type);


--
-- Name: idx_internal_audit_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_internal_audit_dept ON internal_audits (auditee_department);


--
-- Name: idx_internal_audit_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_internal_audit_number ON internal_audits (audit_number);


--
-- Name: idx_internal_audit_planned_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_internal_audit_planned_date ON internal_audits (planned_start_date);


--
-- Name: idx_internal_audit_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_internal_audit_status ON internal_audits (status);


--
-- Name: idx_limit_ingredient_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_limit_ingredient_id ON ingredient_limit_details (ingredient_id);


--
-- Name: idx_mail_hist_domain_source; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mail_hist_domain_source ON mail_dispatch_histories (domain, source_id, is_deleted);


--
-- Name: idx_mail_hist_manufacturer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mail_hist_manufacturer ON mail_dispatch_histories (manufacturer, is_deleted);


--
-- Name: idx_mail_hist_sent_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mail_hist_sent_at ON mail_dispatch_histories (sent_at);


--
-- Name: idx_mail_hist_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mail_hist_status ON mail_dispatch_histories (status, is_deleted);


--
-- Name: idx_mail_sent_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mail_sent_status ON mail_dispatch_histories (sent_at DESC, status);


--
-- Name: idx_manufacturers_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_manufacturers_name ON manufacturers (name);


--
-- Name: idx_material_det_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_material_det_type ON master_packaging_materials (detailed_type);


--
-- Name: idx_material_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_material_type ON master_packaging_materials (type);


--
-- Name: idx_mdp_device_class; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mdp_device_class ON medical_device_products (device_classification);


--
-- Name: idx_mdp_product_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mdp_product_name ON medical_device_products (product_name);


--
-- Name: idx_mdp_udi_di; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mdp_udi_di ON medical_device_products (udi_di);


--
-- Name: idx_mfr_audit_neg_photos; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mfr_audit_neg_photos ON manufacturer_audit_negative_photos (audit_id);


--
-- Name: idx_mfr_audit_pos_photos; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mfr_audit_pos_photos ON manufacturer_audit_positive_photos (audit_id);


--
-- Name: idx_mfr_audits_date_grade; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mfr_audits_date_grade ON manufacturer_audits (audit_date DESC, grade);


--
-- Name: idx_mfr_invite_mfr_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mfr_invite_mfr_id ON manufacturer_invite_tokens (manufacturer_id);


--
-- Name: idx_mfr_invite_token; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mfr_invite_token ON manufacturer_invite_tokens (token);


--
-- Name: idx_mnt_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mnt_date ON maintenance_records (maintenance_date);


--
-- Name: idx_mnt_equipment; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mnt_equipment ON maintenance_records (equipment_id);


--
-- Name: idx_mnt_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mnt_type ON maintenance_records (maintenance_type);


--
-- Name: idx_mr_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mr_number ON management_reviews (review_number);


--
-- Name: idx_mr_review_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mr_review_date ON management_reviews (review_date);


--
-- Name: idx_mr_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mr_status ON management_reviews (status);


--
-- Name: idx_ncr_action_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_action_deleted ON ncr_action_items (is_deleted);


--
-- Name: idx_ncr_action_ncr; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_action_ncr ON ncr_action_items (ncr_id);


--
-- Name: idx_ncr_action_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_action_status ON ncr_action_items (status);


--
-- Name: idx_ncr_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_deleted ON ncr_reports (is_deleted);


--
-- Name: idx_ncr_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_item ON ncr_reports (item_code);


--
-- Name: idx_ncr_lot; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_lot ON ncr_reports (lot_number);


--
-- Name: idx_ncr_num; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_num ON ncr_reports (ncr_number);


--
-- Name: idx_ncr_quarantine; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_quarantine ON ncr_reports (quarantine_status);


--
-- Name: idx_ncr_severity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_severity ON ncr_reports (severity);


--
-- Name: idx_ncr_source; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_source ON ncr_reports (source_type, source_record_id);


--
-- Name: idx_ncr_stage; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_stage ON ncr_reports (stage);


--
-- Name: idx_ncr_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_status ON ncr_reports (status);


--
-- Name: idx_ncr_status_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ncr_status_created ON ncr_reports (status, created_at DESC);


--
-- Name: idx_notifications_created_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_created_at ON notifications (created_at DESC);


--
-- Name: idx_notifications_target_unread; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_target_unread ON notifications (target_username, is_read, is_deleted);


--
-- Name: idx_notifications_user_read; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notifications_user_read ON notifications (target_username, is_read, created_at DESC);


--
-- Name: idx_packaging_space_rules_country; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_packaging_space_rules_country ON packaging_space_rules (country_code);


--
-- Name: idx_packaging_spec_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_packaging_spec_product_id ON packaging_specifications (product_id);


--
-- Name: idx_packaging_specs_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_packaging_specs_product_id ON packaging_specifications (product_id);


--
-- Name: idx_page_guides_page_key; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_page_guides_page_key ON system_page_guides (page_key);


--
-- Name: idx_part11_sec_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_part11_sec_code ON part11_assessment_items (section_code);


--
-- Name: idx_part11_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_part11_status ON part11_assessment_items (compliance_status);


--
-- Name: idx_password_reset_token_hash; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_password_reset_token_hash ON password_reset_tokens (token_hash);


--
-- Name: idx_pkg_spec_components_spec_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pkg_spec_components_spec_id ON packaging_spec_components (spec_id);


--
-- Name: idx_pkg_spec_revisions_spec_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pkg_spec_revisions_spec_id ON packaging_spec_revisions (spec_id);


--
-- Name: idx_pm_images_spec_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pm_images_spec_deleted ON packaging_method_images (packaging_spec_id, deleted_at);


--
-- Name: idx_pol_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pol_category ON official_record_policies (record_category);


--
-- Name: idx_pol_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pol_code ON official_record_policies (policy_code);


--
-- Name: idx_pol_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_pol_type ON official_record_policies (official_original_type);


--
-- Name: idx_prec_rule_name_en; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prec_rule_name_en ON ingredient_precaution_rules (ingredient_name_en);


--
-- Name: idx_prec_rule_name_kr; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prec_rule_name_kr ON ingredient_precaution_rules (ingredient_name_kr);


--
-- Name: idx_prod_audit_mfr_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prod_audit_mfr_status ON production_audit (manufacturer_name, status, upload_date DESC);


--
-- Name: idx_prod_sales_channels_channel_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prod_sales_channels_channel_id ON product_sales_channels (channel_id);


--
-- Name: idx_product_components_item_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_product_components_item_code ON product_components (item_code);


--
-- Name: idx_product_history_product_modified; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_product_history_product_modified ON product_history (product_id, modified_at DESC);


--
-- Name: idx_product_images_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_product_images_product_id ON product_images (product_id);


--
-- Name: idx_product_ingredients_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_product_ingredients_product_id ON product_ingredients (product_id);


--
-- Name: idx_product_test_reports_product_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_product_test_reports_product_id ON product_test_reports (product_id);


--
-- Name: idx_products_active_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_active_created ON products (active, created_at DESC);


--
-- Name: idx_products_brand_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_brand_id ON products (brand_id);


--
-- Name: idx_products_dimensions_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_dimensions_status ON products (status);


--
-- Name: idx_products_is_deleted_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_is_deleted_active ON products (is_deleted, active);


--
-- Name: idx_products_item_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_item_code ON products (item_code);


--
-- Name: idx_products_manufacturer_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_manufacturer_id ON products (manufacturer_id);


--
-- Name: idx_products_mfr_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_mfr_status ON products (manufacturer_id, is_deleted, active, created_at DESC);


--
-- Name: idx_products_parent_item_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_parent_item_code ON products (parent_item_code);


--
-- Name: idx_products_product_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_products_product_name ON products (product_name);


--
-- Name: idx_qaa_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_qaa_deleted ON quality_agreements (is_deleted);


--
-- Name: idx_qaa_expiry; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_qaa_expiry ON quality_agreements (expiry_date);


--
-- Name: idx_qaa_manufacturer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_qaa_manufacturer ON quality_agreements (manufacturer_id);


--
-- Name: idx_qaa_retention; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_qaa_retention ON quality_agreements (retention_expiry_date);


--
-- Name: idx_qaa_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_qaa_status ON quality_agreements (agreement_status);


--
-- Name: idx_ra_assessment_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ra_assessment_no ON risk_assessments (assessment_no);


--
-- Name: idx_ra_is_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ra_is_deleted ON risk_assessments (is_deleted);


--
-- Name: idx_ra_product_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ra_product_name ON risk_assessments (product_name);


--
-- Name: idx_ra_risk_phase; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ra_risk_phase ON risk_assessments (risk_phase);


--
-- Name: idx_ra_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ra_status ON risk_assessments (status);


--
-- Name: idx_ra_target_family; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ra_target_family ON risk_assessments (target_family);


--
-- Name: idx_recall_class; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recall_class ON product_recalls (recall_class);


--
-- Name: idx_recall_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recall_deleted ON product_recalls (is_deleted);


--
-- Name: idx_recall_init_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recall_init_date ON product_recalls (initiation_date);


--
-- Name: idx_recall_item_lot; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recall_item_lot ON product_recalls (item_code, lot_number);


--
-- Name: idx_recall_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recall_number ON product_recalls (recall_number);


--
-- Name: idx_recall_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recall_status ON product_recalls (status);


--
-- Name: idx_reg_inci_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reg_inci_name ON regulatory_ingredients (inci_name);


--
-- Name: idx_rhi_assessment_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rhi_assessment_id ON risk_hazard_items (assessment_id);


--
-- Name: idx_rhi_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rhi_category ON risk_hazard_items (category);


--
-- Name: idx_rhi_ctrl_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rhi_ctrl_status ON risk_hazard_items (control_status);


--
-- Name: idx_rhi_init_accept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rhi_init_accept ON risk_hazard_items (initial_acceptability);


--
-- Name: idx_rhi_is_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rhi_is_deleted ON risk_hazard_items (is_deleted);


--
-- Name: idx_rhi_item_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rhi_item_no ON risk_hazard_items (item_no);


--
-- Name: idx_rhi_res_accept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rhi_res_accept ON risk_hazard_items (residual_acceptability);


--
-- Name: idx_screen_grid_column_screen; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_screen_grid_column_screen ON screen_grid_column (screen_id);


--
-- Name: idx_screen_grid_user_view_screen_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_screen_grid_user_view_screen_user ON screen_grid_user_view (screen_id, user_id);


--
-- Name: idx_spec_product; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_spec_product ON packaging_specifications (product_id);


--
-- Name: idx_stored_files_created_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_stored_files_created_at ON stored_files (created_at);


--
-- Name: idx_sup_eval_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_eval_deleted ON supplier_evaluations (is_deleted);


--
-- Name: idx_sup_eval_grade; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_eval_grade ON supplier_evaluations (evaluation_grade);


--
-- Name: idx_sup_eval_qual; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_eval_qual ON supplier_evaluations (qualification_id);


--
-- Name: idx_sup_eval_year_period; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_eval_year_period ON supplier_evaluations (evaluation_year, evaluation_period);


--
-- Name: idx_sup_qual_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_qual_deleted ON supplier_qualifications (is_deleted);


--
-- Name: idx_sup_qual_grade; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_qual_grade ON supplier_qualifications (supplier_grade);


--
-- Name: idx_sup_qual_manufacturer; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_qual_manufacturer ON supplier_qualifications (manufacturer_id);


--
-- Name: idx_sup_qual_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_qual_status ON supplier_qualifications (approval_status);


--
-- Name: idx_sup_qual_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sup_qual_type ON supplier_qualifications (supplier_type);


--
-- Name: idx_tc_category; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tc_category ON training_courses (category);


--
-- Name: idx_tc_course_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tc_course_code ON training_courses (course_code);


--
-- Name: idx_tc_is_required; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tc_is_required ON training_courses (is_required);


--
-- Name: idx_tc_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tc_status ON training_courses (status);


--
-- Name: idx_tc_target_family; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tc_target_family ON training_courses (target_family);


--
-- Name: idx_tpl_steps_template_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tpl_steps_template_id ON approval_template_steps (template_id);


--
-- Name: idx_tr_course_code; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_course_code ON training_records (course_code);


--
-- Name: idx_tr_course_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_course_id ON training_records (course_id);


--
-- Name: idx_tr_department; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_department ON training_records (department);


--
-- Name: idx_tr_expiry_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_expiry_date ON training_records (expiry_date);


--
-- Name: idx_tr_record_no; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_record_no ON training_records (record_no);


--
-- Name: idx_tr_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_status ON training_records (completion_status);


--
-- Name: idx_tr_training_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_training_date ON training_records (training_date);


--
-- Name: idx_tr_username; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tr_username ON training_records (username);


--
-- Name: idx_trace_batch_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_trace_batch_deleted ON traceability_batches (is_deleted);


--
-- Name: idx_trace_batch_num; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_trace_batch_num ON traceability_batches (batch_number);


--
-- Name: idx_trace_batch_stage; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_trace_batch_stage ON traceability_batches (batch_stage);


--
-- Name: idx_trace_batch_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_trace_batch_status ON traceability_batches (quality_status);


--
-- Name: idx_trace_link_child; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_trace_link_child ON traceability_links (child_batch_number);


--
-- Name: idx_trace_link_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_trace_link_deleted ON traceability_links (is_deleted);


--
-- Name: idx_trace_link_parent; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_trace_link_parent ON traceability_links (parent_batch_number);


--
-- Name: idx_uq_department; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_uq_department ON user_qualifications (department);


--
-- Name: idx_uq_expiry_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_uq_expiry_date ON user_qualifications (expiry_date);


--
-- Name: idx_uq_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_uq_status ON user_qualifications (qualification_status);


--
-- Name: idx_uq_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_uq_type ON user_qualifications (qualification_type);


--
-- Name: idx_uq_username; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_uq_username ON user_qualifications (username);


--
-- Name: idx_users_company_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_company_name ON users (company_name);


--
-- Name: idx_users_department; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_department ON users (department);


--
-- Name: idx_users_enabled_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_enabled_email ON users (enabled, email);


--
-- Name: idx_users_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_name ON users (name);


--
-- Name: idx_vig_authority; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_vig_authority ON vigilance_reports (authority_type);


--
-- Name: idx_vig_awareness_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_vig_awareness_date ON vigilance_reports (awareness_date);


--
-- Name: idx_vig_deleted; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_vig_deleted ON vigilance_reports (is_deleted);


--
-- Name: idx_vig_due_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_vig_due_date ON vigilance_reports (due_date);


--
-- Name: idx_vig_number; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_vig_number ON vigilance_reports (report_number);


--
-- Name: idx_vig_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_vig_status ON vigilance_reports (submission_status);


--
-- Name: idx_wms_inbound_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_wms_inbound_date ON wms_inbound (inbound_date);


--
-- Name: idx_wms_inbound_grn; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_wms_inbound_grn ON wms_inbound (grn_number);


--
-- Name: idx_wms_inbound_mfr_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_wms_inbound_mfr_status ON wms_inbound (manufacturer, overall_status);


--
-- Name: idx_wms_mfr_inbound_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_wms_mfr_inbound_date ON wms_inbound (manufacturer, inbound_date DESC);


--
-- Name: spring_session_ix1; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);


--
-- Name: spring_session_ix2; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);


--
-- Name: spring_session_ix3; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX spring_session_ix3 ON spring_session (principal_name);


--
-- Name: approval_documents approval_documents_doc_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_documents
    ADD CONSTRAINT approval_documents_doc_type_id_fkey FOREIGN KEY (doc_type_id) REFERENCES approval_doc_types(id);


--
-- Name: approval_documents approval_documents_submitted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_documents
    ADD CONSTRAINT approval_documents_submitted_by_fkey FOREIGN KEY (submitted_by) REFERENCES users(id);


--
-- Name: approval_documents approval_documents_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_documents
    ADD CONSTRAINT approval_documents_template_id_fkey FOREIGN KEY (template_id) REFERENCES approval_templates(id);


--
-- Name: approval_history_logs approval_history_logs_actor_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_history_logs
    ADD CONSTRAINT approval_history_logs_actor_user_id_fkey FOREIGN KEY (actor_user_id) REFERENCES users(id);


--
-- Name: approval_history_logs approval_history_logs_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_history_logs
    ADD CONSTRAINT approval_history_logs_document_id_fkey FOREIGN KEY (document_id) REFERENCES approval_documents(id) ON DELETE CASCADE;


--
-- Name: approval_step_instances approval_step_instances_assignee_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_step_instances
    ADD CONSTRAINT approval_step_instances_assignee_user_id_fkey FOREIGN KEY (assignee_user_id) REFERENCES users(id);


--
-- Name: approval_step_instances approval_step_instances_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_step_instances
    ADD CONSTRAINT approval_step_instances_document_id_fkey FOREIGN KEY (document_id) REFERENCES approval_documents(id) ON DELETE CASCADE;


--
-- Name: approval_template_steps approval_template_steps_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_template_steps
    ADD CONSTRAINT approval_template_steps_template_id_fkey FOREIGN KEY (template_id) REFERENCES approval_templates(id) ON DELETE CASCADE;


--
-- Name: approval_templates approval_templates_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_templates
    ADD CONSTRAINT approval_templates_created_by_fkey FOREIGN KEY (created_by) REFERENCES users(id);


--
-- Name: approval_templates approval_templates_doc_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE approval_templates
    ADD CONSTRAINT approval_templates_doc_type_id_fkey FOREIGN KEY (doc_type_id) REFERENCES approval_doc_types(id);


--
-- Name: audit_checklists audit_checklists_internal_audit_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_checklists
    ADD CONSTRAINT audit_checklists_internal_audit_id_fkey FOREIGN KEY (internal_audit_id) REFERENCES internal_audits(id) ON DELETE CASCADE;


--
-- Name: audit_findings audit_findings_audit_checklist_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_findings
    ADD CONSTRAINT audit_findings_audit_checklist_id_fkey FOREIGN KEY (audit_checklist_id) REFERENCES audit_checklists(id) ON DELETE SET NULL;


--
-- Name: audit_findings audit_findings_internal_audit_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_findings
    ADD CONSTRAINT audit_findings_internal_audit_id_fkey FOREIGN KEY (internal_audit_id) REFERENCES internal_audits(id) ON DELETE CASCADE;


--
-- Name: audit_template_groups audit_template_groups_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_template_groups
    ADD CONSTRAINT audit_template_groups_template_id_fkey FOREIGN KEY (template_id) REFERENCES audit_templates(id) ON DELETE CASCADE;


--
-- Name: audit_template_items audit_template_items_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE audit_template_items
    ADD CONSTRAINT audit_template_items_group_id_fkey FOREIGN KEY (group_id) REFERENCES audit_template_groups(id) ON DELETE CASCADE;


--
-- Name: dashboard_widget dashboard_widget_dashboard_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dashboard_widget
    ADD CONSTRAINT dashboard_widget_dashboard_id_fkey FOREIGN KEY (dashboard_id) REFERENCES dynamic_dashboard(id);


--
-- Name: dashboard_widget dashboard_widget_widget_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dashboard_widget
    ADD CONSTRAINT dashboard_widget_widget_id_fkey FOREIGN KEY (widget_id) REFERENCES widget_catalog(id);


--
-- Name: department_roles department_roles_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE department_roles
    ADD CONSTRAINT department_roles_department_id_fkey FOREIGN KEY (department_id) REFERENCES departments(id) ON DELETE CASCADE;


--
-- Name: department_roles department_roles_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE department_roles
    ADD CONSTRAINT department_roles_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);


--
-- Name: dynamic_attachment dynamic_attachment_screen_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_attachment
    ADD CONSTRAINT dynamic_attachment_screen_id_fkey FOREIGN KEY (screen_id) REFERENCES dynamic_screen(id);


--
-- Name: dynamic_dashboard dynamic_dashboard_source_screen_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_dashboard
    ADD CONSTRAINT dynamic_dashboard_source_screen_id_fkey FOREIGN KEY (source_screen_id) REFERENCES dynamic_screen(id);


--
-- Name: dynamic_menu dynamic_menu_parent_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu
    ADD CONSTRAINT dynamic_menu_parent_id_fkey FOREIGN KEY (parent_id) REFERENCES dynamic_menu(id);


--
-- Name: dynamic_menu_permission dynamic_menu_permission_menu_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu_permission
    ADD CONSTRAINT dynamic_menu_permission_menu_id_fkey FOREIGN KEY (menu_id) REFERENCES dynamic_menu(id);


--
-- Name: dynamic_menu_permission dynamic_menu_permission_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu_permission
    ADD CONSTRAINT dynamic_menu_permission_role_id_fkey FOREIGN KEY (role_id) REFERENCES roles(id);


--
-- Name: dynamic_menu dynamic_menu_screen_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE dynamic_menu
    ADD CONSTRAINT dynamic_menu_screen_id_fkey FOREIGN KEY (screen_id) REFERENCES dynamic_screen(id);


--
-- Name: calibration_records fk_calibration_equipment; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE calibration_records
    ADD CONSTRAINT fk_calibration_equipment FOREIGN KEY (equipment_id) REFERENCES equipments(id);


--
-- Name: capa_action_items fk_capa_action_record; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE capa_action_items
    ADD CONSTRAINT fk_capa_action_record FOREIGN KEY (capa_id) REFERENCES capa_records(id) ON DELETE CASCADE;


--
-- Name: packaging_components fk_comp_product; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_components
    ADD CONSTRAINT fk_comp_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;


--
-- Name: complaint_action_items fk_complaint_action_eval; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE complaint_action_items
    ADD CONSTRAINT fk_complaint_action_eval FOREIGN KEY (evaluation_id) REFERENCES complaint_safety_evaluations(id) ON DELETE CASCADE;


--
-- Name: channel_special_notes fk_csn_category; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE channel_special_notes
    ADD CONSTRAINT fk_csn_category FOREIGN KEY (category_id) REFERENCES channel_note_categories(id) ON DELETE CASCADE;


--
-- Name: channel_special_notes fk_csn_channel; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE channel_special_notes
    ADD CONSTRAINT fk_csn_channel FOREIGN KEY (channel_id) REFERENCES sales_channels(id) ON DELETE CASCADE;


--
-- Name: csv_defect_records fk_csv_defect_proj; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_defect_records
    ADD CONSTRAINT fk_csv_defect_proj FOREIGN KEY (project_id) REFERENCES csv_validation_projects(id) ON DELETE CASCADE;


--
-- Name: csv_go_live_approvals fk_csv_golive_proj; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_go_live_approvals
    ADD CONSTRAINT fk_csv_golive_proj FOREIGN KEY (project_id) REFERENCES csv_validation_projects(id) ON DELETE CASCADE;


--
-- Name: csv_test_protocols fk_csv_proto_proj; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE csv_test_protocols
    ADD CONSTRAINT fk_csv_proto_proj FOREIGN KEY (project_id) REFERENCES csv_validation_projects(id) ON DELETE CASCADE;


--
-- Name: design_control_items fk_dci_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE design_control_items
    ADD CONSTRAINT fk_dci_project FOREIGN KEY (project_id) REFERENCES design_projects(id) ON DELETE CASCADE;


--
-- Name: design_review_records fk_drr_project; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE design_review_records
    ADD CONSTRAINT fk_drr_project FOREIGN KEY (project_id) REFERENCES design_projects(id) ON DELETE CASCADE;


--
-- Name: packaging_layers fk_layer_component; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_layers
    ADD CONSTRAINT fk_layer_component FOREIGN KEY (component_id) REFERENCES packaging_components(id) ON DELETE CASCADE;


--
-- Name: ingredient_limit_details fk_limit_ingredient; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ingredient_limit_details
    ADD CONSTRAINT fk_limit_ingredient FOREIGN KEY (ingredient_id) REFERENCES regulatory_ingredients(id) ON DELETE CASCADE;


--
-- Name: document_request_logs fk_log_requirement; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_request_logs
    ADD CONSTRAINT fk_log_requirement FOREIGN KEY (requirement_id) REFERENCES document_requirements(id) ON DELETE CASCADE;


--
-- Name: maintenance_records fk_maintenance_equipment; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE maintenance_records
    ADD CONSTRAINT fk_maintenance_equipment FOREIGN KEY (equipment_id) REFERENCES equipments(id);


--
-- Name: packaging_spec_bom_items fk_master_material; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_bom_items
    ADD CONSTRAINT fk_master_material FOREIGN KEY (master_material_id) REFERENCES master_packaging_materials(id);


--
-- Name: ncr_action_items fk_ncr_action_report; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ncr_action_items
    ADD CONSTRAINT fk_ncr_action_report FOREIGN KEY (ncr_id) REFERENCES ncr_reports(id) ON DELETE CASCADE;


--
-- Name: product_sales_channels fk_p_channel_c; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_sales_channels
    ADD CONSTRAINT fk_p_channel_c FOREIGN KEY (channel_id) REFERENCES sales_channels(id) ON DELETE CASCADE;


--
-- Name: product_sales_channels fk_p_channel_p; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_sales_channels
    ADD CONSTRAINT fk_p_channel_p FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;


--
-- Name: packaging_method_images fk_pm_images_spec; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_images
    ADD CONSTRAINT fk_pm_images_spec FOREIGN KEY (packaging_spec_id) REFERENCES packaging_specifications(id) ON DELETE CASCADE;


--
-- Name: product_packaging_certificates fk_product_certs; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_packaging_certificates
    ADD CONSTRAINT fk_product_certs FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;


--
-- Name: product_images fk_product_images; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_images
    ADD CONSTRAINT fk_product_images FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;


--
-- Name: quality_agreements fk_qaa_manufacturer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE quality_agreements
    ADD CONSTRAINT fk_qaa_manufacturer FOREIGN KEY (manufacturer_id) REFERENCES manufacturers(id) ON DELETE CASCADE;


--
-- Name: quality_agreements fk_qaa_qualification; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE quality_agreements
    ADD CONSTRAINT fk_qaa_qualification FOREIGN KEY (qualification_id) REFERENCES supplier_qualifications(id) ON DELETE SET NULL;


--
-- Name: document_requirements fk_req_custom_type; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_requirements
    ADD CONSTRAINT fk_req_custom_type FOREIGN KEY (custom_document_type_id) REFERENCES custom_document_types(id) ON DELETE SET NULL;


--
-- Name: document_requirements fk_req_manufacturer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_requirements
    ADD CONSTRAINT fk_req_manufacturer FOREIGN KEY (manufacturer_id) REFERENCES manufacturers(id) ON DELETE SET NULL;


--
-- Name: document_requirements fk_req_product; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE document_requirements
    ADD CONSTRAINT fk_req_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE SET NULL;


--
-- Name: risk_hazard_items fk_rhi_assessment; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE risk_hazard_items
    ADD CONSTRAINT fk_rhi_assessment FOREIGN KEY (assessment_id) REFERENCES risk_assessments(id) ON DELETE CASCADE;


--
-- Name: packaging_spec_bom_items fk_spec; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_spec_bom_items
    ADD CONSTRAINT fk_spec FOREIGN KEY (packaging_spec_id) REFERENCES packaging_specifications(id) ON DELETE CASCADE;


--
-- Name: supplier_evaluations fk_sup_eval_qualification; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE supplier_evaluations
    ADD CONSTRAINT fk_sup_eval_qualification FOREIGN KEY (qualification_id) REFERENCES supplier_qualifications(id) ON DELETE CASCADE;


--
-- Name: supplier_qualifications fk_sup_qual_manufacturer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE supplier_qualifications
    ADD CONSTRAINT fk_sup_qual_manufacturer FOREIGN KEY (manufacturer_id) REFERENCES manufacturers(id) ON DELETE CASCADE;


--
-- Name: product_test_reports fk_test_reports_product; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE product_test_reports
    ADD CONSTRAINT fk_test_reports_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;


--
-- Name: users fk_users_manufacturer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE users
    ADD CONSTRAINT fk_users_manufacturer FOREIGN KEY (manufacturer_id) REFERENCES manufacturers(id);


--
-- Name: manufacturer_audit_group_results manufacturer_audit_group_results_audit_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_group_results
    ADD CONSTRAINT manufacturer_audit_group_results_audit_id_fkey FOREIGN KEY (audit_id) REFERENCES manufacturer_audits(id) ON DELETE CASCADE;


--
-- Name: manufacturer_audit_group_results manufacturer_audit_group_results_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_group_results
    ADD CONSTRAINT manufacturer_audit_group_results_group_id_fkey FOREIGN KEY (group_id) REFERENCES audit_template_groups(id);


--
-- Name: manufacturer_audit_negative_photos manufacturer_audit_negative_photos_audit_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_negative_photos
    ADD CONSTRAINT manufacturer_audit_negative_photos_audit_id_fkey FOREIGN KEY (audit_id) REFERENCES manufacturer_audits(id) ON DELETE CASCADE;


--
-- Name: manufacturer_audit_positive_photos manufacturer_audit_positive_photos_audit_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_positive_photos
    ADD CONSTRAINT manufacturer_audit_positive_photos_audit_id_fkey FOREIGN KEY (audit_id) REFERENCES manufacturer_audits(id) ON DELETE CASCADE;


--
-- Name: manufacturer_audit_results manufacturer_audit_results_audit_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_results
    ADD CONSTRAINT manufacturer_audit_results_audit_id_fkey FOREIGN KEY (audit_id) REFERENCES manufacturer_audits(id) ON DELETE CASCADE;


--
-- Name: manufacturer_audit_results manufacturer_audit_results_item_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audit_results
    ADD CONSTRAINT manufacturer_audit_results_item_id_fkey FOREIGN KEY (item_id) REFERENCES audit_template_items(id);


--
-- Name: manufacturer_audits manufacturer_audits_manufacturer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audits
    ADD CONSTRAINT manufacturer_audits_manufacturer_id_fkey FOREIGN KEY (manufacturer_id) REFERENCES manufacturers(id);


--
-- Name: manufacturer_audits manufacturer_audits_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_audits
    ADD CONSTRAINT manufacturer_audits_template_id_fkey FOREIGN KEY (template_id) REFERENCES audit_templates(id);


--
-- Name: manufacturer_files manufacturer_files_manufacturer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_files
    ADD CONSTRAINT manufacturer_files_manufacturer_id_fkey FOREIGN KEY (manufacturer_id) REFERENCES manufacturers(id) ON DELETE CASCADE;


--
-- Name: manufacturer_invite_tokens manufacturer_invite_tokens_manufacturer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE manufacturer_invite_tokens
    ADD CONSTRAINT manufacturer_invite_tokens_manufacturer_id_fkey FOREIGN KEY (manufacturer_id) REFERENCES manufacturers(id);


--
-- Name: master_packaging_material_layers master_packaging_material_layers_master_material_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE master_packaging_material_layers
    ADD CONSTRAINT master_packaging_material_layers_master_material_id_fkey FOREIGN KEY (master_material_id) REFERENCES master_packaging_materials(id) ON DELETE CASCADE;


--
-- Name: packaging_method_template_steps packaging_method_template_steps_template_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE packaging_method_template_steps
    ADD CONSTRAINT packaging_method_template_steps_template_id_fkey FOREIGN KEY (template_id) REFERENCES packaging_method_templates(id) ON DELETE CASCADE;


--
-- Name: screen_form_field screen_form_field_relation_source_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_form_field
    ADD CONSTRAINT screen_form_field_relation_source_id_fkey FOREIGN KEY (relation_source_id) REFERENCES master_data_source(id);


--
-- Name: screen_form_field screen_form_field_sub_page_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_form_field
    ADD CONSTRAINT screen_form_field_sub_page_id_fkey FOREIGN KEY (sub_page_id) REFERENCES screen_sub_page(id);


--
-- Name: screen_grid_column screen_grid_column_relation_source_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_column
    ADD CONSTRAINT screen_grid_column_relation_source_id_fkey FOREIGN KEY (relation_source_id) REFERENCES master_data_source(id);


--
-- Name: screen_grid_column screen_grid_column_screen_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_column
    ADD CONSTRAINT screen_grid_column_screen_id_fkey FOREIGN KEY (screen_id) REFERENCES dynamic_screen(id);


--
-- Name: screen_grid_user_view screen_grid_user_view_column_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_user_view
    ADD CONSTRAINT screen_grid_user_view_column_id_fkey FOREIGN KEY (column_id) REFERENCES screen_grid_column(id);


--
-- Name: screen_grid_user_view screen_grid_user_view_screen_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_grid_user_view
    ADD CONSTRAINT screen_grid_user_view_screen_id_fkey FOREIGN KEY (screen_id) REFERENCES dynamic_screen(id);


--
-- Name: screen_search_field screen_search_field_catalog_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_search_field
    ADD CONSTRAINT screen_search_field_catalog_id_fkey FOREIGN KEY (catalog_id) REFERENCES search_field_catalog(id);


--
-- Name: screen_search_field screen_search_field_screen_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_search_field
    ADD CONSTRAINT screen_search_field_screen_id_fkey FOREIGN KEY (screen_id) REFERENCES dynamic_screen(id);


--
-- Name: screen_sub_page screen_sub_page_parent_screen_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE screen_sub_page
    ADD CONSTRAINT screen_sub_page_parent_screen_id_fkey FOREIGN KEY (parent_screen_id) REFERENCES dynamic_screen(id);


--
-- Name: search_field_catalog search_field_catalog_relation_source_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE search_field_catalog
    ADD CONSTRAINT search_field_catalog_relation_source_id_fkey FOREIGN KEY (relation_source_id) REFERENCES master_data_source(id);


--
-- Name: spring_session_attributes spring_session_attributes_fk; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE spring_session_attributes
    ADD CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id) REFERENCES spring_session(primary_id) ON DELETE CASCADE;


--
-- PostgreSQL database dump complete
--


-- Essential Baseline Reference Data

-- Seed: roles (6 rows)
INSERT INTO roles (id, role_key, display_name, description, is_system_role, created_at, updated_at, allowed_menus, dashboard_layout_id, allowed_permissions) VALUES (2, 'ROLE_SALES', '영업담당자', '데이터 조회 및 대시보드 열람 전용', true, '2026-12-21 22:55:18.144187', '2026-12-21 22:55:18.144187', NULL, NULL, NULL);
INSERT INTO roles (id, role_key, display_name, description, is_system_role, created_at, updated_at, allowed_menus, dashboard_layout_id, allowed_permissions) VALUES (3, 'ROLE_MANUFACTURER', '제조사 담당자', '자사 제품 품질 정보 입력 권한', true, '2026-12-21 22:55:18.144187', '2026-12-21 22:55:18.144187', NULL, NULL, NULL);
INSERT INTO roles (id, role_key, display_name, description, is_system_role, created_at, updated_at, allowed_menus, dashboard_layout_id, allowed_permissions) VALUES (4, 'ROLE_ADMIN', '시스템 관리자', '전체 시스템 관리 및 설정 권한', true, '2026-12-21 22:55:18.144187', '2026-12-21 22:55:18.144187', NULL, NULL, NULL);
INSERT INTO roles (id, role_key, display_name, description, is_system_role, created_at, updated_at, allowed_menus, dashboard_layout_id, allowed_permissions) VALUES (6, 'ROLE_USER', '일반 사용자', '기본 대시보드 접근 권한 (승인 대기)', true, '2026-12-21 22:55:18.144187', '2026-12-21 22:55:18.144187', NULL, NULL, NULL);
INSERT INTO roles (id, role_key, display_name, description, is_system_role, created_at, updated_at, allowed_menus, dashboard_layout_id, allowed_permissions) VALUES (1, 'ROLE_RESPONSIBLE_SALES', '화장품책임판매관리자', '영업 및 사용자 승인 관리 권한', true, '2026-12-21 22:55:18.144187', '2026-12-21 22:55:18.144187', '{"dashboard":["VIEW"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"],"packagingTemplates":["VIEW","EDIT"],"spaceRatioCalculator":["VIEW","EDIT"],"outboxCalculator":["VIEW","EDIT"]}', NULL, NULL);
INSERT INTO roles (id, role_key, display_name, description, is_system_role, created_at, updated_at, allowed_menus, dashboard_layout_id, allowed_permissions) VALUES (5, 'ROLE_QUALITY', '품질 담당자', '입고 품질 검사 및 상태 판정 권한', true, '2026-12-21 22:55:18.144187', '2026-12-21 22:55:18.144187', '{"dashboard":["VIEW"],"approvalPending":["VIEW","EDIT"],"approvalSubmitted":["VIEW","EDIT"],"approvalInProgress":["VIEW","EDIT"],"approvalCompleted":["VIEW","EDIT"],"approvalRejected":["VIEW","EDIT"],"approvalReference":["VIEW","EDIT"],"approvalHistory":["VIEW","EDIT"]}', NULL, NULL);

-- Seed: notification_settings (4 rows)
INSERT INTO notification_settings (id, setting_key, event_type, event_name, display_name, recipient_role, target_roles, email_enabled, in_app_enabled, description, source_domain, source_action) VALUES (2, NULL, 'NEW_CLAIM_SHARE', NULL, '신규 클레임 공유', NULL, 'ROLE_MANUFACTURER', true, true, '품질담당자가 신규 클레임을 등록하고 제조사에 공유했을 때 발생합니다.', 'CLAIM', 'CREATE');
INSERT INTO notification_settings (id, setting_key, event_type, event_name, display_name, recipient_role, target_roles, email_enabled, in_app_enabled, description, source_domain, source_action) VALUES (1, NULL, 'MFR_SUBMIT_CAPA', NULL, '제조사 대책서 제출', NULL, 'ROLE_QUALITY,ROLE_RESPONSIBLE_SALES,ROLE_ADMIN', true, true, '제조사에서 재발방지 대책 조치 결과를 수립하여 제출했을 때 발생합니다.', 'CLAIM', 'UPDATE');
INSERT INTO notification_settings (id, setting_key, event_type, event_name, display_name, recipient_role, target_roles, email_enabled, in_app_enabled, description, source_domain, source_action) VALUES (3, NULL, 'RE_REQUEST_CAPA', NULL, '대책 재요청 (반려)', NULL, 'ROLE_MANUFACTURER', true, true, '제조사가 제출한 대책이 미흡하여 재발방지 대책을 다시 수립하라고 요청했을 때 발생합니다.', 'CLAIM', 'UPDATE');
INSERT INTO notification_settings (id, setting_key, event_type, event_name, display_name, recipient_role, target_roles, email_enabled, in_app_enabled, description, source_domain, source_action) VALUES (4, NULL, 'NEW_AUDIT', NULL, '신규 생산감사 통보', NULL, 'ROLE_MANUFACTURER', true, true, '품질팀에서 신규 생산감사 일정을 수립하여 공유했을 때 발생합니다.', 'AUDIT', 'CREATE');

-- Seed: sales_channels (13 rows)
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (5, '일본/오프라인(JP/OFF)', '일본 오프라인 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'JP-OFF', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', false, 1500, true, '표기금지', '전 품목 사용기한 착인 또는 압인 금지, 제조번호만 착인 또는 압인\n일문 패키지\n인박스, 아웃박스, 팔레트 현품표에 사용기한 기재 금지\n인박스(+현품표) 필수\n기획세트의 경우 모든 구성품의 로트 착인하며, 인박스·아웃박스·팔레트 현품표에도 모든 구성품의 로트 착인', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL);
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (1, '일반(GENERAL)', '일반 유통채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'GENERAL', '아주팔레트', '아주팔레트 (1,100 x 1,100 mm)', false, 1500, false, 'YYYY.MM.DD까지', NULL, false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (2, '올리브영(OY)', '올리브영 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'OY', '아주팔레트', '아주팔레트 (1,100 x 1,100 mm)', false, 1050, false, 'YYYY.MM.DD까지', '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요(부직포·발포지·폐지·신문지 사용 금지)\n인박스 현품표 사용 시 바코드 미기재 필수', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (3, '군마트(PX)', '군마트 PX 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'PX', '아주팔레트', '아주팔레트 (1,100 x 1,100 mm)', false, 1050, false, 'YYYY.MM.DD까지', '용기 및 단상자에 군마트용 문구 기재 확인 필수\n아웃박스 바코드 별도 운영 - 반드시 확인 후 아웃박스 현품표에 아웃박스 바코드 기재 필요', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (10, '올리브영/역직구(OY/US)', '올리브영 역직구 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'OY-US', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', false, 1500, true, 'YYYY.MM.DD까지', '인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요\n인박스 현품표 사용 시 바코드 미기재 필수', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (13, '할랄(HALAL)', '할랄 인증 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'HALAL', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', true, 1500, true, 'YYYY.MM.DD까지', '신설 예정 — 규칙 미확정, 사양서 작성 시 수동 확인 필요', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지', '제조일자 (Mfg. Date): YYYY.MM.DD
사용기한 (Exp. Date): YYYY.MM.DD까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (4, '일본/온라인(JP/ON)', '일본 온라인 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'JP-ON', '아주팔레트', '아주팔레트 (1,100 x 1,100 mm)', false, 1500, false, 'MM-DD-YYYY까지', '7매 마스크 품목에 한해 제조번호만 압인하며, 사용기한 압인 금지', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (6, '일본/아마존(JP/AMZ)', '일본 아마존 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'JP-AMZ', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', false, 1500, true, 'MM-DD-YYYY까지', '일문 패키지 + AMZ바코드(X바코드)\n7매 마스크 품목의 경우 지퍼백 포장 시 주의사항 문구 표시 필수: ※ご注意ください※\nこのビニール袋には、7枚入りマスクパック가 [7袋]入っています。\n出荷時は[1袋ずつ]取り出して出荷してください。 (7매와 1매입 글자 굵게 표시)', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (7, '글로벌(GLB)', '글로벌 수출 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'GLB', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', false, 1500, true, 'MM-DD-YYYY까지', NULL, false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (8, '미국/아마존(US/AMZ)', '미국 아마존 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'US-AMZ', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', true, 1500, true, 'MM-DD-YYYY까지', 'AMZ바코드(X바코드) 확인 필수', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (12, '미국/OTC(OTC)', '미국 OTC 의약외품 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'OTC', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', false, 1500, true, 'MM-DD-YYYY까지', '미국생산 시 수출용 목재 팔렛트 (GMA훈증 필수)로 변경 요망', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지', '제조일자 (Mfg. Date): MM-DD-YYYY
사용기한 (Exp. Date): MM-DD-YYYY까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (9, '유럽(EU)', '유럽 수출 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'EU', '수출용 검은색 일회용 팔레트', '1,100 x 1,100 mm', true, 1500, true, 'DD.MM.YYYY까지', NULL, false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): DD.MM.YYYY
사용기한 (Exp. Date): DD.MM.YYYY까지', '제조일자 (Mfg. Date): DD.MM.YYYY
사용기한 (Exp. Date): DD.MM.YYYY까지', '제조일자 (Mfg. Date): DD.MM.YYYY
사용기한 (Exp. Date): DD.MM.YYYY까지');
INSERT INTO sales_channels (id, name, description, active, updated_by, created_at, updated_at, channel_code, pallet_type, pallet_spec, channel_sticker_required, max_stack_height_mm, pad_and_frame_required, exp_date_format, special_notes, is_deleted, pop_required, cushioning_standard, unit_box_marking_rule, inbox_label_marking_rule, outbox_label_marking_rule, pallet_label_marking_rule, set_container_marking_display, set_unit_box_marking_rule, set_inbox_label_marking_rule, set_outbox_label_marking_rule, set_pallet_label_marking_rule, set_cushioning_standard, set_pallet_height_limit, set_channel_sticker_standard, inbox_date_format, outbox_date_format, pallet_date_format) VALUES (11, '유럽/아마존(EU/AMZ)', '유럽 아마존 채널', true, 'SYSTEM', '2026-12-21 22:55:19.707684', '2026-12-21 22:55:19.707684', 'EU-AMZ', '수출용 목재 팔렛트', '수출용 목재 팔렛트(1219*1016*120) - 바닥보드 5개 / 훈증처리(GMA) 필수', true, 1500, true, 'DD.MM.YYYY까지', 'AMZ바코드(X바코드) 확인 필수', false, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '제조일자 (Mfg. Date): DD.MM.YYYY
사용기한 (Exp. Date): DD.MM.YYYY까지', '제조일자 (Mfg. Date): DD.MM.YYYY
사용기한 (Exp. Date): DD.MM.YYYY까지', '제조일자 (Mfg. Date): DD.MM.YYYY
사용기한 (Exp. Date): DD.MM.YYYY까지');

-- Seed: bom_categories (33 rows)
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (1, '용기', 'PET병', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (2, '용기', '초자(유리)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (3, '용기', '알루미늄 튜브', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (4, '용기', 'PP용기', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (5, '용기', '파우치', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (6, '용기', '합성수지 용기(헤비브로우, 트레이)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (7, '용기', '기타 용기', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (8, '캡·펌프', '원터치캡', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (9, '캡·펌프', '막캡(스크류캡)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (10, '캡·펌프', '일자 캡', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (11, '캡·펌프', '미스트 펌프', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (12, '캡·펌프', '로션 펌프', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (13, '캡·펌프', '스포이드(드로퍼)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (14, '캡·펌프', '기타 캡/펌프', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (15, '단상자·라벨', 'CCP 단상자', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (16, '단상자·라벨', '일반 종이 단상자', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (17, '단상자·라벨', '방수 라벨(PP/PET)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (18, '단상자·라벨', '은박 라벨', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (19, '단상자·라벨', '수축 필름(수축라벨)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (20, '단상자·라벨', '봉합 라벨', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (21, '단상자·라벨', '기타 단상자/라벨', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (22, '인박스·아웃박스', '인박스(골판지)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (23, '인박스·아웃박스', '아웃박스(골판지)', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (24, '인박스·아웃박스', '간지/패드', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (25, '인박스·아웃박스', '에어캡/완충재', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (26, '인박스·아웃박스', '테이프/밴딩', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (27, '인박스·아웃박스', '기타 포장박스', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (28, '부속품', '스푼/스파츌라', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (29, '부속품', '실링지', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (30, '부속품', '박킹', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (31, '부속품', '리드/속뚜껑', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (32, '부속품', '도구가이드/설명서', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');
INSERT INTO bom_categories (id, main_type, sub_type, active, updated_by, created_at, updated_at) VALUES (33, '부속품', '기타 부속품', true, 'SYSTEM', '2026-12-21 22:55:21.399879', '2026-12-21 22:55:21.399879');

-- Seed: packaging_space_rules (9 rows)
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (1, 'KR_GENERAL', 'KR', '한국 단위 일반 화장품 (향수 제외)', 10, 30, 5, false, 2, '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1 / KS T 1303', '2024-04-30', '내용량 30mL/30g 이하 단위 화장품 제외, 고정·완충재 가산 여유치 5mm(2.5mm×2), 2차 이내 포장', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (2, 'KR_CLEANSING', 'KR', '한국 인체·두발 세정용 화장품', 15, 30, 5, false, 2, '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1', '2024-04-30', '샴푸·바디워시·클렌징 등 세정용 15% 이하, 내용량 30mL/30g 이하 제외', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (3, 'KR_SET_STANDARD', 'KR', '한국 종합제품(기획세트) 일반 완충재', 25, NULL, 5, false, 2, '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1', '2024-04-30', '종합제품 25% 이하 (고정·완충재 5mm 가산)', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (4, 'KR_SET_PVC', 'KR', '한국 종합제품(복합합성수지/PVC 받침·완충재)', 20, NULL, 5, false, 2, '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 별표1', '2024-04-30', '복합합성수지 또는 PVC 재질 받침·완충재 사용 시 20% 이하', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (5, 'KR_PARCEL', 'KR', '한국 수송용 택배 포장', 50, NULL, 5, false, 1, '제품의 포장재질·포장방법에 관한 기준 등에 관한 규칙 (일회용 수송포장)', '2024-04-30', '일회용 수송포장 공간비율 50% 이하 (1차 이내)', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (6, 'EU_TRANSPORT', 'EU', 'EU PPWR 집합·운송·이커머스 포장', 50, NULL, 0, true, NULL, 'Regulation (EU) 2025/40 (PPWR) Article 24', '2026-08-12', '최대 공극률 50% 이하 (에어캡·종이 등 Void fill도 빈 공간으로 산입). 판매포장은 기능상 최소한 축소 의무(이중벽·가짜 바닥 금지)', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (7, 'CN_GB23350', 'CN', '중국 GB 23350-2021 화장품 과대포장 제한', 30, NULL, 0, false, 4, 'GB 23350-2021 限制商品过度包装要求 食品和化妆品', '2023-09-01', '순함량 구간별 상한(<=1:85%, 1~5:70%, 5~15:60%, 15~30:50%, 30~50:40%, >50:30%), 필요공간계수 k(액체 9.0 등), 포장층수 4층 이하', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (8, 'US_FPLA', 'US', '미국 FDA FPLA / 캘리포니아 Slack-fill', NULL, NULL, 0, false, NULL, 'FDA FDCA §362(d) / FPLA / California B&P §12606', '2024-01-01', '고정 % 상한 대신 비기능적 빈 공간(Non-functional Slack-fill) 오도 금지 정성 평가', NULL, NULL);
INSERT INTO packaging_space_rules (id, rule_key, country_code, rule_name, max_ratio_pct, exempt_volume_ml, cushion_allowance_mm, count_void_fill_as_empty, max_layers, law_name, effective_date, notes, updated_by, updated_at) VALUES (9, 'JP_VOLUNTARY', 'JP', '일본 화장품공업협회 적정포장 자율규제', NULL, NULL, 0, false, NULL, '일본화장품공업연합회(JCIA) 적정포장 가이드라인', '2024-01-01', '자율 규제 가이드라인 기반 과대포장 지양 권고', NULL, NULL);

-- Seed: dynamic_screen (2 rows)
INSERT INTO dynamic_screen (id, screen_code, screen_name, screen_type, api_endpoint, target_table, description, enable_row_selection, row_selection_mode, is_active, created_at, updated_at) VALUES (1, 'SCR_NOTION_PRODUCT', '제품 메타 다이나믹 뷰 (Notion형)', 'GRID', '/api/products', 'products', 'Notion 속성형 제품 동적 그리드 및 사용자 커스텀 컬럼 뷰', true, 'MULTI', true, '2026-12-21 22:55:22.340856', '2026-12-21 22:55:22.340856');
INSERT INTO dynamic_screen (id, screen_code, screen_name, screen_type, api_endpoint, target_table, description, enable_row_selection, row_selection_mode, is_active, created_at, updated_at) VALUES (2, 'SCR_DYNAMIC_CLAIM', '클레임 다이나믹 분석 뷰', 'GRID', '/api/claims', 'claims', '규칙 기반 대시보드 자동 연동 클레임 그리드', true, 'MULTI', true, '2026-12-21 22:55:22.340856', '2026-12-21 22:55:22.340856');

-- Seed: dynamic_menu (94 rows)
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (1, NULL, '동적 화면 관리', 'DYNAMIC_ROOT', 90, NULL, '⚡', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (2, 1, '제품 메타 그리드 (Notion형)', 'DYN_MENU_PRODUCT', 1, 1, '📋', true, 'DYNAMIC');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (3, 1, '클레임 다이나믹 분석', 'DYN_MENU_CLAIM', 2, 2, '📊', true, 'DYNAMIC');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (4, NULL, '시스템 관리', 'SYSTEM_ROOT', 10, NULL, '🛠️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (5, NULL, '현황 모니터링', 'MONITORING_ROOT', 20, NULL, '📊', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (6, NULL, '전자결재', 'APPROVAL_ROOT', 30, NULL, '📋', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (7, NULL, '품목 코드 관리', 'PRODUCTS_ROOT', 40, NULL, '🏷️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (8, NULL, '제조사 관리', 'PARTNER_ROOT', 50, NULL, '🏭', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (9, NULL, 'Audit 센터', 'AUDIT_ROOT', 60, NULL, '🔍', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (10, NULL, '생산 및 품질 관리', 'QUALITY_ROOT', 70, NULL, '🛡️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (11, NULL, '포장재 관리', 'PACKAGING_ROOT', 80, NULL, '📦', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (12, NULL, '입고 및 품질 검사', 'INBOUND_ROOT', 90, NULL, '📥', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (13, NULL, 'CX 클레임 관리', 'CLAIM_ROOT', 100, NULL, '💔', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (14, 4, '화면 및 메뉴 관리', 'SYS_MENU_MANAGEMENT', 96, NULL, '📁', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (15, 4, '화면 위치 관리', 'SYS_SCREEN_POSITION', 2, NULL, '🧭', false, 'DYNAMIC');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (16, 5, '시스템 대시보드', 'SYS_DASHBOARD', 10, NULL, '📊', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (17, 5, '전체공지', 'SYS_ANNOUNCEMENTS', 20, NULL, '📢', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (18, 5, '수신 알림 확인', 'SYS_NOTIFICATIONS', 30, NULL, '🔔', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (19, 6, '결재 대기함', 'SYS_APPROVAL_PENDING', 10, NULL, '⏳', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (20, 6, '기안 문서함', 'SYS_APPROVAL_SUBMITTED', 20, NULL, '📤', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (21, 6, '진행 중 문서', 'SYS_APPROVAL_IN_PROGRESS', 30, NULL, '🔄', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (22, 6, '결재 완료함', 'SYS_APPROVAL_COMPLETED', 40, NULL, '✅', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (23, 6, '반려 문서함', 'SYS_APPROVAL_REJECTED', 50, NULL, '❌', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (24, 6, '참조 문서함', 'SYS_APPROVAL_REFERENCE', 60, NULL, '👀', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (25, 6, '내 결재 내역', 'SYS_APPROVAL_HISTORY', 70, NULL, '📜', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (26, 6, '결재 문서유형 관리', 'SYS_APPROVAL_DOC_TYPES', 80, NULL, '📑', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (27, 6, '결재선 템플릿 빌더', 'SYS_APPROVAL_TEMPLATES', 90, NULL, '📐', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (28, 6, '결재 알림 설정', 'SYS_APPROVAL_NOTI_RULES', 100, NULL, '🔔', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (29, 4, '사용자 승인 관리', 'SYS_USERS', 10, NULL, '👥', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (30, 4, '권한 관리', 'SYS_ROLES', 20, NULL, '🔐', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (31, 4, '사용자 접근 로그', 'SYS_ACCESS_LOGS', 30, NULL, '🕒', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (32, 4, '시스템 변경 이력', 'SYS_LOGS', 40, NULL, '📜', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (33, 4, '버그 리포트 관리', 'SYS_BUG_REPORTS', 50, NULL, '🐞', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (34, 4, '가이드 관리', 'SYS_GUIDE_MGMT', 60, NULL, '📖', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (35, 4, '대시보드 제작/관리', 'SYS_DASHBOARD_MGMT', 70, NULL, '🎨', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (36, 4, '데이터 복구 (휴지통)', 'SYS_TRASH_BIN', 80, NULL, '🗑️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (37, 4, '제조사 전달 메일 관리', 'SYS_MAIL_TEMPLATES', 90, NULL, '📧', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (38, 4, '알림 설정 관리', 'SYS_NOTI_SETTINGS', 92, NULL, '🔔', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (39, 7, '제품코드 마스터', 'SYS_PRODUCTS', 20, NULL, '📦', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (40, 7, '제품코드 대시보드', 'SYS_PRODUCT_DASHBOARD', 10, NULL, '📊', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (41, 7, '브랜드 마스터 관리', 'SYS_BRANDS', 40, NULL, '🏷️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (42, 7, '유통 채널 관리', 'SYS_SALES_CHANNELS', 50, NULL, '🌐', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (43, 7, '성분 안전성 검토 (Global Compliance)', 'SYS_INGREDIENT_COMPLIANCE', 80, NULL, '🧪', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (44, 7, '구성품 BOM 마스터 관리', 'SYS_BOM_MASTER', 60, NULL, '📏', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (45, 7, 'BOM 유형 설정/관리', 'SYS_BOM_CATEGORIES', 90, NULL, '⚙️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (46, 8, '제조사 정보 관리', 'SYS_MANUFACTURERS', 10, NULL, '🏭', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (47, 8, '제조사 구분 관리', 'SYS_MANUFACTURER_CATEGORIES', 20, NULL, '📂', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (48, 8, '제조사 협업 가이드', 'SYS_MANUFACTURER_GUIDE', 30, NULL, '🤝', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (49, 9, '제조사 Audit 관리', 'SYS_MANUFACTURER_AUDITS', 20, NULL, '📝', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (50, 9, '제조사 Audit 대시보드', 'SYS_MANUFACTURER_AUDIT_DASHBOARD', 10, NULL, '📊', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (51, 9, '제조사 점검항목 관리', 'SYS_MANUFACTURER_AUDIT_ITEMS', 30, NULL, '📋', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (52, 10, '신제품 생산감리 (사진감리)', 'SYS_QUALITY_PHOTO_AUDIT', 20, NULL, '📸', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (53, 10, '생산감리 대시보드', 'SYS_PRODUCTION_AUDIT_DASHBOARD', 10, NULL, '📊', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (54, 10, '필수 품질서류 관리', 'SYS_DOCUMENT_REQUESTS', 30, NULL, '📋', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (55, 11, '포장공정 템플릿 관리', 'SYS_PACKAGING_TEMPLATES', 10, NULL, '📋', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (56, 11, '포장공간비율 계산기', 'SYS_SPACE_RATIO_CALCULATOR', 20, NULL, '📐', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (57, 11, '아웃박스 규격 계산기', 'SYS_OUTBOX_CALCULATOR', 30, NULL, '📦', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (58, 12, '입고 품질 검사 대시보드', 'SYS_QUALITY_DASHBOARD', 10, NULL, '🚚', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (59, 12, '입고 품질 관리', 'SYS_QUALITY', 20, NULL, '📦', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (60, 12, '시장출하 적부판정 기록', 'SYS_RELEASE_RECORD', 40, NULL, '📄', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (61, 13, '클레임 조회 및 입력', 'SYS_CLAIMS', 30, NULL, '🔍', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (62, 13, '클레임 대시보드', 'SYS_CLAIM_DASHBOARD', 10, NULL, '📈', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (63, 13, 'LOT PPM 분석 & 근본원인', 'SYS_LOT_PPM_DASHBOARD', 20, NULL, '📉', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (64, 7, '기본 마스터', 'DIV_PROD_MASTER', 1, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (65, 7, 'BOM/구성품 관리', 'DIV_PROD_BOM', 55, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (66, 6, '개인 결재함', 'DIV_APPR_PERSONAL', 1, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (67, 6, '결재선 마스터 설정', 'DIV_APPR_CONFIG', 75, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (68, 4, '사용자 및 보안', 'DIV_SYS_SECURITY', 1, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (69, 4, '운영 모니터링', 'DIV_SYS_OPS', 35, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (70, 4, '설정 및 유지보수', 'DIV_SYS_MAINT', 65, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (71, 4, '화면 관리', 'DIV_SYS_SCREEN', 95, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (72, 13, '클레임 운영', 'DIV_CLAIM_OPS', 1, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (73, 1, '동적 메타 관리', 'DIV_DYNAMIC_META', 1, NULL, '➖', true, 'DIVIDER');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (74, 7, '제품코드별 포장재 조회', 'SYS_PRODUCT_BOM_INQUIRY', 70, NULL, '📦', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (75, NULL, '표준 업무 매뉴얼', 'MANUAL_ROOT', 65, NULL, '📖', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (76, 75, '표준 품질경영 매뉴얼 (SOP)', 'SYS_SOP_MANUAL', 10, NULL, '📑', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (77, 75, '규제 표준 가이드 (ISO 13485/22716)', 'SYS_REGULATORY_GUIDE', 20, NULL, '⚖️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (78, 7, '의료기기 품목 마스터', 'SYS_MEDICAL_DEVICE_PRODUCTS', 30, NULL, '🩺', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (79, 75, '통제문서 및 개정관리 (DMS)', 'SYS_CONTROLLED_DOCS', 30, NULL, '📂', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (80, 75, '교육훈련 및 자격관리', 'SYS_TRAINING_MGMT', 40, NULL, '🎓', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (81, 75, '위험관리 (ISO 14971)', 'SYS_RISK_MGMT', 50, NULL, '⚠️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (82, 75, '설계개발 및 DHF (ISO 13485)', 'SYS_DESIGN_CONTROLS', 60, NULL, '📐', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (83, 75, '변경관리 (ISO 13485/22716)', 'SYS_CHANGE_CONTROL', 70, NULL, '🔄', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (84, 75, '공급업체·위탁제조 관리 (ISO 13485/22716)', 'SYS_SUPPLIER_MGMT', 80, NULL, '🏭', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (85, 75, '외부연계 및 추적성 (ISO 13485/22716)', 'SYS_TRACEABILITY', 90, NULL, '🌐', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (86, 75, '부적합품 관리 및 출하승인 (ISO 13485/22716 NCR)', 'SYS_NCR_MGMT', 100, NULL, '⚠️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (87, 75, '고객불만 및 시판후이상사례 (ISO 13485/22716)', 'SYS_COMPLAINT_SAFETY', 110, NULL, '🛡️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (88, 75, '시정 및 예방조치 (ISO 13485 CAPA)', 'SYS_CAPA_MGMT', 120, NULL, '🛠️', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (89, 75, '규제보고 및 제품회수 (Vigilance & Recall)', 'SYS_VIGILANCE_RECALL', 130, NULL, '🚨', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (90, 75, '시설·설비 및 교정·환경 (ISO 13485/22716)', 'SYS_FACILITY_MGMT', 140, NULL, '🔧', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (91, 75, '내부심사·자체점검·경영검토 (ISO 13485/22716)', 'SYS_INTERNAL_AUDIT', 150, NULL, '📋', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (92, 75, '공식 원본·전자서명 (21 CFR Part 11)', 'SYS_OFFICIAL_RECORDS', 160, NULL, '🔏', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (93, 75, 'CSV 밸리데이션·운영승인 (GAMP 5)', 'SYS_CSV_VALIDATION', 170, NULL, '✅', true, 'SYSTEM');
INSERT INTO dynamic_menu (id, parent_id, menu_name, menu_code, menu_order, screen_id, icon, is_active, menu_type) VALUES (94, 12, '성적서 요청 이력', 'SYS_COA_HISTORY', 30, NULL, '📜', true, 'SYSTEM');

-- Seed: dynamic_menu_permission (96 rows)
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (1, 3, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (2, 1, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (3, 2, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (4, 14, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (5, 9, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (6, 7, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (7, 15, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (8, 4, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (9, 13, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (10, 5, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (11, 11, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (12, 12, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (13, 10, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (14, 6, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (15, 8, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (16, 61, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (17, 43, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (18, 19, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (19, 37, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (20, 35, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (21, 52, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (22, 63, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (23, 24, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (24, 32, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (25, 55, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (26, 38, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (27, 47, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (28, 54, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (29, 16, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (30, 53, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (31, 40, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (32, 56, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (33, 44, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (34, 23, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (35, 36, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (36, 46, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (37, 22, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (38, 49, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (39, 58, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (40, 21, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (41, 45, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (42, 60, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (43, 39, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (44, 51, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (45, 57, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (46, 31, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (47, 17, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (48, 33, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (49, 50, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (50, 34, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (51, 59, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (52, 42, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (53, 18, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (54, 29, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (55, 41, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (56, 62, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (57, 20, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (58, 28, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (59, 48, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (60, 30, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (61, 25, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (62, 26, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (63, 27, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (64, 65, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (65, 78, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (66, 68, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (67, 73, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (68, 77, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (69, 75, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (70, 70, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (71, 67, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (72, 69, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (73, 76, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (74, 66, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (75, 72, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (76, 71, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (77, 64, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (78, 74, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (79, 79, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (80, 80, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (81, 81, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (82, 82, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (83, 83, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (84, 84, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (85, 85, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (86, 86, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (87, 87, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (88, 88, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (89, 89, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (90, 90, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (91, 91, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (92, 92, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (93, 93, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (94, 94, 4, true, true, true, true);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (95, 94, 5, true, true, true, false);
INSERT INTO dynamic_menu_permission (id, menu_id, role_id, can_view, can_create, can_edit, can_delete) VALUES (96, 94, 1, true, true, true, false);

-- Advance sequences after seed inserts
ALTER SEQUENCE bom_categories_id_seq RESTART WITH 34;
ALTER SEQUENCE dynamic_menu_id_seq RESTART WITH 95;
ALTER SEQUENCE dynamic_menu_permission_id_seq RESTART WITH 97;
ALTER SEQUENCE dynamic_screen_id_seq RESTART WITH 3;
ALTER SEQUENCE notification_settings_id_seq RESTART WITH 5;
ALTER SEQUENCE packaging_space_rules_id_seq RESTART WITH 10;
ALTER SEQUENCE roles_id_seq RESTART WITH 7;
ALTER SEQUENCE sales_channels_id_seq RESTART WITH 14;
