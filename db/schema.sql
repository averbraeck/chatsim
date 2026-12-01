-- =====================================================================
-- ChatSim schema -- MariaDB 10.6+ (developed against 11.x)
-- Usage:  sudo mariadb < db/schema.sql
--         (if you ran the stage-1 schema already:  DROP DATABASE chatsim;  first)
--
-- Model:  game_session  1 --- n  users
--         game_session  1 --- n  conversations (direct | group) --- n members (users of THAT session)
--         conversation  1 --- n  messages --- (0..1 attachment, n receipts)
-- Everything a player can see belongs to exactly one game session. Composite foreign keys make the
-- database itself refuse cross-session members or senders who are not members of the conversation.
--
-- * Column types are chosen for jOOQ code generation: signed integers (-> Long/Integer, never ULong) and
--   VARCHAR + CHECK instead of ENUM (-> plain String). TINYINT(1) is generated as Boolean for is_* columns.
-- * All timestamps are UTC, DATETIME(3). The apps run SET time_zone='+00:00' on every pooled
--   connection, so DEFAULT CURRENT_TIMESTAMP(3) is UTC as well.
-- * game_* columns hold in-game time (from the session's own clock); NULL when the session has none.
-- * Nothing is ever deleted: users are deactivated, sessions are closed, messages stay.
-- * Images live in MEDIUMBLOB columns (max 16 MB each), in separate tables so message listings stay light.
-- =====================================================================

DROP DATABASE IF EXISTS chatsim;
CREATE DATABASE IF NOT EXISTS chatsim CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE chatsim;
SET NAMES utf8mb4;

-- ---------------------------------------------------------------- admins (global, not per session)
CREATE TABLE admins (
  id            BIGINT NOT NULL AUTO_INCREMENT,
  username      VARCHAR(50)     NOT NULL,
  password_hash VARCHAR(100)    NOT NULL,
  created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uq_admins_username (username)
) ENGINE=InnoDB;

-- ---------------------------------------------------------------- game sessions
-- status: preparing = players cannot log in yet (admin sets up users/groups/pre-filled messages)
--         active    = players can log in and chat
--         closed    = no more logins; data stays for analysis
-- Each session has its OWN game clock, so parallel sessions can run in different game times.
CREATE TABLE game_sessions (
  id               BIGINT NOT NULL AUTO_INCREMENT,
  code             VARCHAR(20)     NOT NULL,              -- short join code, e.g. 'ALPHA7' (login form / URL)
  name             VARCHAR(100)    NOT NULL,
  description      VARCHAR(500)    NOT NULL DEFAULT '',
  status           VARCHAR(10)     NOT NULL DEFAULT 'preparing',
  clock_mode       VARCHAR(10)     NOT NULL DEFAULT 'none',         -- 'none' | 'scaled'; add 'http' (game-time server) to the CHECK later
  game_start       DATETIME(3)     NULL,                  -- scaled: game time at clock_real_start
  clock_real_start DATETIME(3)     NULL,                  -- scaled: real (UTC) moment the game clock starts
  clock_speed      DOUBLE          NOT NULL DEFAULT 1,    -- scaled: game seconds per real second
  created_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  started_at       DATETIME(3)     NULL,
  ended_at         DATETIME(3)     NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_session_code (code),
  CONSTRAINT ck_session_status CHECK (status IN ('preparing','active','closed')),
  CONSTRAINT ck_session_clock_mode CHECK (clock_mode IN ('none','scaled')),
  CONSTRAINT ck_session_clock CHECK (clock_mode = 'none'
                                     OR (game_start IS NOT NULL AND clock_real_start IS NOT NULL))
) ENGINE=InnoDB;

-- ----------------------------------------------------------------- users (one row per person PER session)
-- Someone who plays in two sessions gets two users, each with a blank (or pre-filled) chat history.
CREATE TABLE users (
  id              BIGINT NOT NULL AUTO_INCREMENT,
  game_session_id BIGINT NOT NULL,
  username        VARCHAR(50)     NOT NULL,               -- unique within the session (case-insensitive)
  display_name    VARCHAR(100)    NOT NULL,
  about           VARCHAR(140)    NOT NULL DEFAULT '',
  password_hash   VARCHAR(100)    NOT NULL,               -- BCrypt
  qr_token        VARCHAR(64)     NULL,                   -- secret in the login QR code (globally unique); NULL = QR login off
  is_npc          TINYINT(1)      NOT NULL DEFAULT 0,     -- scripted non-player character (for analysis)
  is_active       TINYINT(1)      NOT NULL DEFAULT 1,
  created_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  last_login_at   DATETIME(3)     NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_users_session_username (game_session_id, username),
  UNIQUE KEY uq_users_id_session (id, game_session_id),   -- target of the composite foreign keys below
  UNIQUE KEY uq_users_qr_token (qr_token),
  CONSTRAINT fk_user_session FOREIGN KEY (game_session_id) REFERENCES game_sessions (id)
) ENGINE=InnoDB;

CREATE TABLE user_avatars (
  user_id    BIGINT NOT NULL,
  mime_type  VARCHAR(100)    NOT NULL,
  data       MEDIUMBLOB      NOT NULL,
  updated_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (user_id),
  CONSTRAINT fk_avatar_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB;

-- --------------------------------------------------------- conversations
CREATE TABLE conversations (
  id              BIGINT NOT NULL AUTO_INCREMENT,
  game_session_id BIGINT NOT NULL,
  type            VARCHAR(10)     NOT NULL,               -- 'direct' | 'group' (see ck_conv_shape)
  title           VARCHAR(100)    NULL,                   -- groups only
  direct_key      VARCHAR(41)     NULL,                   -- direct only: "<lowUserId>:<highUserId>" -> one chat per pair
  created_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uq_conv_direct_key (direct_key),
  UNIQUE KEY uq_conv_id_session (id, game_session_id),
  KEY ix_conv_session (game_session_id),
  CONSTRAINT fk_conv_session FOREIGN KEY (game_session_id) REFERENCES game_sessions (id),
  CONSTRAINT ck_conv_shape CHECK (
       (type = 'direct' AND direct_key IS NOT NULL AND title IS NULL)
    OR (type = 'group'  AND direct_key IS NULL     AND title IS NOT NULL))
) ENGINE=InnoDB;

-- game_session_id is repeated here on purpose: the two composite FKs force conversation and user
-- to belong to the same session.
CREATE TABLE conversation_members (
  conversation_id BIGINT NOT NULL,
  user_id         BIGINT NOT NULL,
  game_session_id BIGINT NOT NULL,
  joined_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (conversation_id, user_id),
  KEY ix_members_user (user_id, game_session_id),
  CONSTRAINT fk_member_conv FOREIGN KEY (conversation_id, game_session_id)
      REFERENCES conversations (id, game_session_id),
  CONSTRAINT fk_member_user FOREIGN KEY (user_id, game_session_id)
      REFERENCES users (id, game_session_id)
) ENGINE=InnoDB;

-- -------------------------------------------------------------- messages
-- The composite FK guarantees that the sender is a member of the conversation (and so of its session).
-- is_scripted = 1 marks pre-filled messages created by the admin app (created_at may be backdated).
CREATE TABLE messages (
  id              BIGINT NOT NULL AUTO_INCREMENT,
  conversation_id BIGINT NOT NULL,
  sender_id       BIGINT NOT NULL,
  client_msg_id   CHAR(36)        NULL,                   -- UUID from the browser: makes retries idempotent
  msg_type        VARCHAR(10)     NOT NULL DEFAULT 'text',   -- 'text' | 'image'
  body            TEXT            NULL,                   -- text, or the caption of an image
  is_scripted     TINYINT(1)      NOT NULL DEFAULT 0,
  created_at      DATETIME(3)     NOT NULL,               -- UTC, set by the server
  game_time       DATETIME(3)     NULL,                   -- in-game time of the session, set by the server
  PRIMARY KEY (id),
  KEY ix_msg_conv (conversation_id, id),
  KEY ix_msg_created (created_at),
  UNIQUE KEY uq_msg_client (sender_id, client_msg_id),
  CONSTRAINT ck_msg_type CHECK (msg_type IN ('text','image')),
  CONSTRAINT fk_msg_sender_member FOREIGN KEY (conversation_id, sender_id)
      REFERENCES conversation_members (conversation_id, user_id)
) ENGINE=InnoDB;

CREATE TABLE attachments (
  id         BIGINT   NOT NULL AUTO_INCREMENT,
  message_id BIGINT   NOT NULL,
  mime_type  VARCHAR(100)      NOT NULL,
  file_name  VARCHAR(255)      NULL,
  size_bytes INT      NOT NULL,
  width      SMALLINT NULL,                      -- lets the UI reserve space before the image loads
  height     SMALLINT NULL,
  data       MEDIUMBLOB        NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_attachment_message (message_id),
  CONSTRAINT fk_attachment_msg FOREIGN KEY (message_id) REFERENCES messages (id)
) ENGINE=InnoDB;

-- One row per message per recipient (created together with the message):
--   sent      = the message row exists                                  -> single tick
--   delivered = delivered_at set (arrived in the recipient's browser)   -> double grey tick
--   read      = read_at set (visible in the opened conversation)        -> double blue tick
-- In a group the sender sees "delivered/read" once ALL other members have it.
-- Unread count of a user = rows with read_at IS NULL (ix_receipt_unread).
-- Pre-filled (scripted) messages get receipts with read_at already set, so they do not show as unread.
CREATE TABLE message_receipts (
  message_id          BIGINT NOT NULL,
  user_id             BIGINT NOT NULL,           -- the recipient
  delivered_at        DATETIME(3)     NULL,
  read_at             DATETIME(3)     NULL,
  delivered_game_time DATETIME(3)     NULL,
  read_game_time      DATETIME(3)     NULL,
  PRIMARY KEY (message_id, user_id),
  KEY ix_receipt_unread (user_id, read_at),
  CONSTRAINT fk_receipt_msg  FOREIGN KEY (message_id) REFERENCES messages (id),
  CONSTRAINT fk_receipt_user FOREIGN KEY (user_id)    REFERENCES users (id)
) ENGINE=InnoDB;

-- ----------------------------------------------------------- login audit
CREATE TABLE login_events (
  id              BIGINT NOT NULL AUTO_INCREMENT,
  game_session_id BIGINT NULL,                   -- NULL when the session code was unknown
  user_id         BIGINT NULL,                   -- NULL when the username does not exist
  username_tried  VARCHAR(50)     NULL,
  event           VARCHAR(20)     NOT NULL,               -- login_password | login_qr | login_failed | logout
  ip              VARCHAR(45)     NULL,
  user_agent      VARCHAR(255)    NULL,
  created_at      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY ix_login_user (user_id, created_at),
  KEY ix_login_session (game_session_id, created_at),
  CONSTRAINT ck_login_event CHECK (event IN ('login_password','login_qr','login_failed','logout')),
  CONSTRAINT fk_login_session FOREIGN KEY (game_session_id) REFERENCES game_sessions (id),
  CONSTRAINT fk_login_user    FOREIGN KEY (user_id)         REFERENCES users (id)
) ENGINE=InnoDB;

-- ------------------------------------------------------ analysis views
-- Point analysts / R / Python / pandas at these; they contain no password hashes or tokens.
-- Always filter or group on session_code: one database holds all sessions.
CREATE OR REPLACE VIEW v_user_export AS
SELECT u.id AS user_id, gs.code AS session_code, u.username, u.display_name,
       u.is_npc, u.is_active, u.created_at, u.last_login_at
  FROM users u
  JOIN game_sessions gs ON gs.id = u.game_session_id;

CREATE OR REPLACE VIEW v_message_export AS
SELECT m.id                 AS message_id,
       gs.code              AS session_code,
       gs.name              AS session_name,
       m.created_at         AS utc_created,
       m.game_time          AS game_time,
       c.id                 AS conversation_id,
       c.type               AS conversation_type,
       c.title              AS conversation_title,
       (SELECT GROUP_CONCAT(u2.username ORDER BY u2.username SEPARATOR ', ')
          FROM conversation_members cm
          JOIN users u2 ON u2.id = cm.user_id
         WHERE cm.conversation_id = c.id) AS participants,
       su.username          AS sender_username,
       su.display_name      AS sender_display_name,
       m.msg_type           AS msg_type,
       m.body               AS body,
       m.is_scripted        AS is_scripted,
       a.mime_type          AS attachment_mime,
       a.size_bytes         AS attachment_bytes
  FROM messages m
  JOIN conversations c ON c.id = m.conversation_id
  JOIN game_sessions gs ON gs.id = c.game_session_id
  JOIN users su        ON su.id = m.sender_id
  LEFT JOIN attachments a ON a.message_id = m.id;

CREATE OR REPLACE VIEW v_receipt_export AS
SELECT r.message_id,
       gs.code              AS session_code,
       m.conversation_id,
       su.username          AS sender_username,
       ru.username          AS recipient_username,
       m.created_at         AS sent_utc,
       r.delivered_at       AS delivered_utc,
       r.read_at            AS read_utc,
       m.game_time          AS sent_game_time,
       r.delivered_game_time,
       r.read_game_time,
       TIMESTAMPDIFF(SECOND, m.created_at, r.read_at) AS read_delay_s
  FROM message_receipts r
  JOIN messages m       ON m.id  = r.message_id
  JOIN conversations c  ON c.id  = m.conversation_id
  JOIN game_sessions gs ON gs.id = c.game_session_id
  JOIN users su         ON su.id = m.sender_id
  JOIN users ru         ON ru.id = r.user_id;
