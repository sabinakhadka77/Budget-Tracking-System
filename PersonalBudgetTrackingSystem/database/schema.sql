-- Personal Budget Tracking System - MySQL 8.x schema
-- Run once in MySQL Workbench (or: mysql -u root -p < database/schema.sql)
--
-- NOTE: if you created a database from the earlier starter ZIP, drop it first
--       (DROP DATABASE personal_budget;) - this schema replaces it.

CREATE DATABASE IF NOT EXISTS personal_budget
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE personal_budget;

-- ---------------------------------------------------------------- users
CREATE TABLE IF NOT EXISTS users (
    id              INT AUTO_INCREMENT PRIMARY KEY,
    full_name       VARCHAR(100) NOT NULL,
    email           VARCHAR(150) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,            -- PBKDF2 hash, never plain text
    failed_attempts INT NOT NULL DEFAULT 0,           -- login throttling
    locked_until    DATETIME NULL DEFAULT NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_users_email UNIQUE (email)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------- categories
CREATE TABLE IF NOT EXISTS categories (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    user_id     INT NOT NULL,
    name        VARCHAR(50) NOT NULL,
    type        ENUM('INCOME','EXPENSE') NOT NULL,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_cat UNIQUE (user_id, name, type),
    CONSTRAINT fk_cat_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------- savings goals
CREATE TABLE IF NOT EXISTS savings_goals (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    user_id        INT NOT NULL,
    title          VARCHAR(100) NOT NULL,
    target_amount  DECIMAL(12,2) NOT NULL,
    current_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    target_date    DATE NULL,
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_goal_target  CHECK (target_amount > 0),
    CONSTRAINT chk_goal_current CHECK (current_amount >= 0),
    CONSTRAINT fk_goal_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS savings_contributions (
    id                INT AUTO_INCREMENT PRIMARY KEY,
    goal_id           INT NOT NULL,
    user_id           INT NOT NULL,
    amount            DECIMAL(12,2) NOT NULL,
    contribution_date DATE NOT NULL,
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_contrib_amt CHECK (amount > 0),
    CONSTRAINT fk_contrib_goal FOREIGN KEY (goal_id) REFERENCES savings_goals(id) ON DELETE CASCADE,
    CONSTRAINT fk_contrib_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_contrib_user_goal (user_id, goal_id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------- transactions
-- To remove a user by hand, delete that user's transactions first
-- (category_id is RESTRICT so a category in use can never disappear silently).
CREATE TABLE IF NOT EXISTS transactions (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    user_id          INT NOT NULL,
    category_id      INT NOT NULL,
    type             ENUM('INCOME','EXPENSE') NOT NULL,
    amount           DECIMAL(12,2) NOT NULL,
    transaction_date DATE NOT NULL,
    description      VARCHAR(255) NOT NULL DEFAULT '',
    contribution_id  INT NULL,                     -- set when created by a savings contribution
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_amt CHECK (amount > 0),
    CONSTRAINT fk_tx_user     FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_tx_category FOREIGN KEY (category_id) REFERENCES categories(id),
    CONSTRAINT fk_tx_contrib  FOREIGN KEY (contribution_id) REFERENCES savings_contributions(id) ON DELETE SET NULL,
    INDEX idx_tx_user_date (user_id, transaction_date),
    INDEX idx_tx_user_cat  (user_id, category_id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------- budgets
-- category_id NULL = overall monthly budget. MySQL treats NULLs as distinct in
-- UNIQUE keys, so category_key (NULL -> 0) is what enforces one overall budget
-- per user per month.
CREATE TABLE IF NOT EXISTS budgets (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    user_id      INT NOT NULL,
    budget_month DATE NOT NULL,                    -- always the 1st of the month
    category_id  INT NULL,
    category_key INT GENERATED ALWAYS AS (IFNULL(category_id, 0)) STORED,
    limit_amount DECIMAL(12,2) NOT NULL,
    CONSTRAINT chk_budget_limit CHECK (limit_amount > 0),
    CONSTRAINT uq_budget UNIQUE (user_id, budget_month, category_key),
    CONSTRAINT fk_budget_user     FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_budget_category FOREIGN KEY (category_id) REFERENCES categories(id)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------- recurring
CREATE TABLE IF NOT EXISTS recurring_transactions (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    user_id       INT NOT NULL,
    category_id   INT NOT NULL,
    type          ENUM('INCOME','EXPENSE') NOT NULL,
    amount        DECIMAL(12,2) NOT NULL,
    description   VARCHAR(255) NOT NULL DEFAULT '',
    frequency     ENUM('WEEKLY','MONTHLY') NOT NULL,
    anchor_date   DATE NOT NULL,                   -- original start date (avoids month-end drift)
    next_due_date DATE NOT NULL,
    is_active     BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_rec_amt CHECK (amount > 0),
    CONSTRAINT fk_rec_user     FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_rec_category FOREIGN KEY (category_id) REFERENCES categories(id),
    INDEX idx_rec_user_due (user_id, next_due_date)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------- audit log
CREATE TABLE IF NOT EXISTS audit_log (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    INT NOT NULL,
    action     VARCHAR(20) NOT NULL,
    entity     VARCHAR(30) NOT NULL,
    entity_id  INT NULL,
    details    VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_audit_user_time (user_id, created_at)
) ENGINE=InnoDB;
