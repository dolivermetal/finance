begin;

create table finance.credential (
  idt_credential bigserial not null,
  idt_person bigint not null,
  des_login varchar(150) not null,
  des_password_hash varchar(100) not null,
  ind_active bpchar(1) not null default 'Y',
  dat_creation timestamp not null,
  dat_update timestamp not null,
  constraint credential_pk primary key (idt_credential),
  constraint credential_uk01 unique (des_login),
  constraint credential_uk02 unique (idt_person),
  constraint credential_fk01 foreign key (idt_person) references finance.person(idt_person)
);

create table finance.refresh_token (
  idt_refresh_token bigserial not null,
  cod_token_hash varchar(64) not null,
  cod_family varchar(40) not null,
  idt_credential bigint not null,
  dat_expiration timestamp not null,
  dat_revocation timestamp null,
  dat_creation timestamp not null,
  constraint refresh_token_pk primary key (idt_refresh_token),
  constraint refresh_token_uk01 unique (cod_token_hash),
  constraint refresh_token_fk01 foreign key (idt_credential) references finance.credential(idt_credential)
);

create index refresh_token_ix01 on finance.refresh_token (idt_credential, cod_family);

commit;
