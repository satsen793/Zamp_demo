create table vendor (
  id bigint auto_increment primary key,
  code varchar(20) not null unique,
  name varchar(200) not null,
  tax_id varchar(40) not null unique,
  bank_account varchar(60) not null,
  email varchar(200),
  status varchar(20) not null
);

create table purchase_order (
  id bigint auto_increment primary key,
  po_number varchar(40) not null unique,
  vendor_id bigint not null,
  description varchar(300) not null,
  currency varchar(3) not null,
  amount decimal(15,2) not null,
  issued_on date not null,
  status varchar(20) not null,
  constraint fk_po_vendor foreign key (vendor_id) references vendor (id)
);

create table purchase_order_line (
  purchase_order_id bigint not null,
  line_no int not null,
  description varchar(300) not null,
  quantity decimal(15,3) not null,
  unit_price decimal(15,2) not null,
  primary key (purchase_order_id, line_no),
  constraint fk_line_po foreign key (purchase_order_id) references purchase_order (id)
);

create table invoice_run (
  id bigint auto_increment primary key,
  file_name varchar(255) not null,
  file_hash varchar(64) not null,
  status varchar(20) not null,
  auto_decision varchar(20),
  summary varchar(1000),
  extractor varchar(120),
  extracted_json text,
  vendor_name varchar(200),
  invoice_number varchar(80),
  po_number varchar(40),
  po_inferred boolean not null,
  currency varchar(3),
  net_amount decimal(15,2),
  total_amount decimal(15,2),
  processing_ms bigint,
  created_at timestamp(3) not null,
  completed_at timestamp(3) null,
  reviewed_by varchar(100),
  review_note varchar(1000),
  reviewed_at timestamp(3) null
);
create index ix_run_status on invoice_run (status);

create table run_document (
  run_id bigint primary key,
  content longblob not null,
  constraint fk_doc_run foreign key (run_id) references invoice_run (id)
);

create table run_stage (
  id bigint auto_increment primary key,
  run_id bigint not null,
  seq int not null,
  code varchar(20) not null,
  status varchar(20) not null,
  summary varchar(1000),
  started_at timestamp(3) null,
  duration_ms bigint,
  constraint uq_stage unique (run_id, seq),
  constraint fk_stage_run foreign key (run_id) references invoice_run (id)
);

create table run_check (
  id bigint auto_increment primary key,
  run_id bigint not null,
  stage varchar(20) not null,
  code varchar(40) not null,
  title varchar(120) not null,
  outcome varchar(20) not null,
  message varchar(1000) not null,
  expected_value varchar(300),
  actual_value varchar(300),
  constraint fk_check_run foreign key (run_id) references invoice_run (id)
);

create table posted_invoice (
  id bigint auto_increment primary key,
  vendor_id bigint not null,
  purchase_order_id bigint not null,
  run_id bigint,
  invoice_number varchar(80) not null,
  number_key varchar(80) not null,
  invoice_date date not null,
  service_period varchar(20),
  currency varchar(3) not null,
  net_amount decimal(15,2) not null,
  total_amount decimal(15,2) not null,
  line_text varchar(2000),
  file_hash varchar(64),
  constraint uq_vendor_invoice unique (vendor_id, number_key),
  constraint fk_posted_vendor foreign key (vendor_id) references vendor (id),
  constraint fk_posted_po foreign key (purchase_order_id) references purchase_order (id)
);

create table audit_event (
  id bigint auto_increment primary key,
  run_id bigint not null,
  at timestamp(3) not null,
  actor varchar(100) not null,
  action varchar(60) not null,
  detail varchar(1000),
  constraint fk_audit_run foreign key (run_id) references invoice_run (id)
);
