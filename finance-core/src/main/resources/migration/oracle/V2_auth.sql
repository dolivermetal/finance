/*########################################################################################################*/
-- +-----------------------------------------------------------------------------------------------------+--
--                          realiza criacao da tabela credential
-- +-----------------------------------------------------------------------------------------------------+--
create sequence finance_adm.sq_credential_idt
    maxvalue     999999999999999999
    minvalue     1
    start with   1
    increment by 1
    cache        50
    noorder;

create public synonym sq_credential_idt for finance_adm.sq_credential_idt;

create table finance_adm.credential (
    idt_credential                 number(18)      default finance_adm.sq_credential_idt.nextval not null,
    idt_person                     number(18)      not null,
    des_login                      varchar2(150)   not null,
    des_password_hash              varchar2(100)   not null,
    ind_active                     varchar2(1)     default 'Y' not null,
    dat_creation                   timestamp       default systimestamp not null,
    dat_update                     timestamp       default systimestamp not null
  ) tablespace tsdfinance01 initrans 4;

create public synonym credential for finance_adm.credential;

alter table finance_adm.credential
    add constraint credential_pk primary key (idt_credential) using index initrans 8 tablespace tsifinance01;

alter table finance_adm.credential
    add constraint credential_person_fk foreign key (idt_person)
    references finance_adm.person (idt_person) enable novalidate;

create unique index finance_adm.credential_uk01 on finance_adm.credential (des_login) initrans 8 tablespace tsifinance01 online;
alter table finance_adm.credential  add constraint credential_uk01 unique (des_login) using index finance_adm.credential_uk01;

create unique index finance_adm.credential_uk02 on finance_adm.credential (idt_person) initrans 8 tablespace tsifinance01 online;
alter table finance_adm.credential  add constraint credential_uk02 unique (idt_person) using index finance_adm.credential_uk02;


/*########################################################################################################*/
-- +-----------------------------------------------------------------------------------------------------+--
--                          realiza criacao da tabela refresh_token
-- +-----------------------------------------------------------------------------------------------------+--
create sequence finance_adm.sq_refresh_token_idt
    maxvalue     999999999999999999
    minvalue     1
    start with   1
    increment by 1
    cache        50
    noorder;

create public synonym sq_refresh_token_idt for finance_adm.sq_refresh_token_idt;

create table finance_adm.refresh_token (
    idt_refresh_token              number(18)      default finance_adm.sq_refresh_token_idt.nextval not null,
    cod_token_hash                 varchar2(64)    not null,
    cod_family                     varchar2(40)    not null,
    idt_credential                 number(18)      not null,
    dat_expiration                 timestamp       not null,
    dat_revocation                 timestamp       null,
    dat_creation                   timestamp       default systimestamp not null
  ) tablespace tsdfinance01 initrans 4;

create public synonym refresh_token for finance_adm.refresh_token;

alter table finance_adm.refresh_token
    add constraint refresh_token_pk primary key (idt_refresh_token) using index initrans 8 tablespace tsifinance01;

alter table finance_adm.refresh_token
    add constraint credential_refresh_token_fk foreign key (idt_credential)
    references finance_adm.credential (idt_credential) enable novalidate;

create unique index finance_adm.refresh_token_uk01 on finance_adm.refresh_token (cod_token_hash) initrans 8 tablespace tsifinance01 online;
alter table finance_adm.refresh_token  add constraint refresh_token_uk01 unique (cod_token_hash) using index finance_adm.refresh_token_uk01;

create index finance_adm.refresh_token_ix01 on finance_adm.refresh_token (idt_credential, cod_family) initrans 8 tablespace tsifinance01 online;
