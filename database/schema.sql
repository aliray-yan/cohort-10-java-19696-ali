/* ============================================================================
   Contact Management System - SQL Server schema (T-SQL)

   This script mirrors the JPA entities (User, Contact, ContactEmail, ContactPhone).
   You do NOT need it for local development: with the default setting
   (spring.jpa.hibernate.ddl-auto=update) Hibernate creates the same tables when the API starts.

   Use it when you prefer to own the schema (DBAs, production):
     1. Run this script, e.g.   sqlcmd -S localhost -U sa -I -b -i database/schema.sql
        (-I enables QUOTED_IDENTIFIER, -b exits on SQL errors, and omitting -P prompts for the password)
     2. Start the API with     JPA_DDL_AUTO=none
     Flyway still runs at startup and needs permission to change the schema. If the API's login must not have it,
     also set SPRING_FLYWAY_ENABLED=false and run the scripts in backend/src/main/resources/db/migration yourself.
   ============================================================================ */

SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO

IF DB_ID(N'contactsdb') IS NULL
    CREATE DATABASE contactsdb;
GO

USE contactsdb;
GO

/* ---------------------------------------------------------------------------
   users - application accounts. A user registers with an email, a phone number, or both.
   ("users" because USER is a reserved word in SQL Server.)
   --------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.users', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.users (
        id             BIGINT IDENTITY(1,1) NOT NULL,
        first_name     NVARCHAR(100)        NOT NULL,
        last_name      NVARCHAR(100)        NOT NULL,
        email          VARCHAR(254)         NULL,
        phone          VARCHAR(20)          NULL,
        password_hash  VARCHAR(100)         NOT NULL,   -- BCrypt hash, never the password itself
        security_key   CHAR(36)             NOT NULL,
        created_at     DATETIMEOFFSET(6)    NOT NULL CONSTRAINT df_users_created_at DEFAULT SYSDATETIMEOFFSET(),
        CONSTRAINT pk_users PRIMARY KEY (id),
        CONSTRAINT ck_users_email_or_phone CHECK (email IS NOT NULL OR phone IS NOT NULL)
    );

END
GO

-- Add a per-account token binding to databases created by older versions of this project.
IF COL_LENGTH(N'dbo.users', N'security_key') IS NULL
BEGIN
    ALTER TABLE dbo.users ADD security_key CHAR(36) NULL;
END
GO

UPDATE dbo.users
   SET security_key = CONVERT(CHAR(36), NEWID())
 WHERE security_key IS NULL;
GO

-- Only when still nullable: SQL Server refuses to alter a column that an index already depends on.
IF COLUMNPROPERTY(OBJECT_ID(N'dbo.users', N'U'), N'security_key', 'AllowsNull') = 1
    ALTER TABLE dbo.users ALTER COLUMN security_key CHAR(36) NOT NULL;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.users') AND name = N'ux_users_security_key'
)
    CREATE UNIQUE INDEX ux_users_security_key ON dbo.users (security_key);
GO

-- A plain UNIQUE constraint would allow only ONE row with a NULL email (SQL Server treats NULLs as equal),
-- so uniqueness is enforced with filtered indexes that ignore NULLs. Keep these checks outside the table
-- creation block so rerunning the script repairs indexes after a partially completed setup.
IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.users') AND name = N'ux_users_email'
)
    CREATE UNIQUE INDEX ux_users_email ON dbo.users (email) WHERE email IS NOT NULL;
GO

IF NOT EXISTS (
    SELECT 1 FROM sys.indexes
    WHERE object_id = OBJECT_ID(N'dbo.users') AND name = N'ux_users_phone'
)
    CREATE UNIQUE INDEX ux_users_phone ON dbo.users (phone) WHERE phone IS NOT NULL;
GO

/* ---------------------------------------------------------------------------
   contacts - one address-book entry; belongs to exactly one user
   --------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.contacts', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.contacts (
        id          BIGINT IDENTITY(1,1) NOT NULL,
        owner_id    BIGINT               NOT NULL,
        first_name  NVARCHAR(100)        NOT NULL,
        last_name   NVARCHAR(100)        NOT NULL,
        title       NVARCHAR(150)        NULL,
        created_at  DATETIMEOFFSET(6)    NOT NULL CONSTRAINT df_contacts_created_at DEFAULT SYSDATETIMEOFFSET(),
        updated_at  DATETIMEOFFSET(6)    NOT NULL CONSTRAINT df_contacts_updated_at DEFAULT SYSDATETIMEOFFSET(),
        CONSTRAINT pk_contacts PRIMARY KEY (id),
        CONSTRAINT fk_contacts_owner FOREIGN KEY (owner_id) REFERENCES dbo.users (id) ON DELETE CASCADE
    );

    -- serves the paginated, name-sorted list and the first/last name search of one user
    CREATE INDEX ix_contacts_owner_name ON dbo.contacts (owner_id, last_name, first_name);
END
GO

/* ---------------------------------------------------------------------------
   contact_emails - labelled email addresses (WORK, PERSONAL, OTHER)
   --------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.contact_emails', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.contact_emails (
        id          BIGINT IDENTITY(1,1) NOT NULL,
        contact_id  BIGINT               NOT NULL,
        label       VARCHAR(20)          NOT NULL,
        address     VARCHAR(254)         NOT NULL,
        CONSTRAINT pk_contact_emails PRIMARY KEY (id),
        CONSTRAINT fk_contact_emails_contact FOREIGN KEY (contact_id) REFERENCES dbo.contacts (id) ON DELETE CASCADE,
        CONSTRAINT ck_contact_emails_label CHECK (label IN ('WORK', 'PERSONAL', 'OTHER'))
    );
    CREATE INDEX ix_contact_emails_contact ON dbo.contact_emails (contact_id);
END
GO

/* ---------------------------------------------------------------------------
   contact_phones - labelled phone numbers (WORK, HOME, PERSONAL, MOBILE, OTHER)
   --------------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.contact_phones', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.contact_phones (
        id            BIGINT IDENTITY(1,1) NOT NULL,
        contact_id    BIGINT               NOT NULL,
        label         VARCHAR(20)          NOT NULL,
        phone_number  VARCHAR(25)          NOT NULL,
        CONSTRAINT pk_contact_phones PRIMARY KEY (id),
        CONSTRAINT fk_contact_phones_contact FOREIGN KEY (contact_id) REFERENCES dbo.contacts (id) ON DELETE CASCADE,
        CONSTRAINT ck_contact_phones_label CHECK (label IN ('WORK', 'HOME', 'PERSONAL', 'MOBILE', 'OTHER'))
    );
    CREATE INDEX ix_contact_phones_contact ON dbo.contact_phones (contact_id);
END
GO
