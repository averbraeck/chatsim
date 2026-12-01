package org.chatsim.common.tools;

import com.zaxxer.hikari.HikariDataSource;
import org.chatsim.common.config.AppConfig;
import org.chatsim.common.db.Db;
import org.chatsim.common.security.PasswordHasher;
import org.chatsim.common.security.Tokens;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

import java.util.ArrayList;
import java.util.List;

import static org.chatsim.common.jooq.Tables.*;

/**
 * DEVELOPMENT ONLY (the admin app replaces this in stage 4): creates an active game session with
 * three users (alice, bob, carol; password "demo1234") and a group "Team", and prints QR login URLs.
 *
 * Eclipse: Run As > Java Application, VM argument -Dchatsim.config=/path/chatsim.properties
 * Maven:   mvn -q -pl chatsim-common exec:java -Dexec.mainClass=org.chatsim.common.tools.DevSeed
 *              -Dchatsim.config=/path/chatsim.properties [-Dexec.args=OTHERCODE]
 */
public final class DevSeed {

    private DevSeed() {}

    public static void main(String[] args) throws Exception {
        AppConfig cfg = AppConfig.load();
        String code = args.length > 0 ? args[0] : "DEMO1";
        String baseUrl = cfg.get("chat.publicUrl", "http://localhost:8080/chat");

        try (HikariDataSource ds = Db.createDataSource(cfg, "devseed")) {
            DSLContext dsl = Db.createDsl(ds);
            if (dsl.fetchExists(GAME_SESSIONS, GAME_SESSIONS.CODE.eq(code))) {
                System.out.println("Game session '" + code + "' already exists; nothing done.");
                return;
            }
            String hash = PasswordHasher.hash("demo1234");
            String[][] people = {{"alice", "Alice"}, {"bob", "Bob"}, {"carol", "Carol"}};

            dsl.transaction(c -> {
                DSLContext tx = DSL.using(c);
                long sid = tx.insertInto(GAME_SESSIONS)
                        .set(GAME_SESSIONS.CODE, code)
                        .set(GAME_SESSIONS.NAME, "Demo session")
                        .set(GAME_SESSIONS.STATUS, "active")
                        .returning(GAME_SESSIONS.ID).fetchOne().get(GAME_SESSIONS.ID);

                List<Long> ids = new ArrayList<>();
                for (String[] p : people) {
                    String token = Tokens.random(24);
                    long uid = tx.insertInto(USERS)
                            .set(USERS.GAME_SESSION_ID, sid)
                            .set(USERS.USERNAME, p[0])
                            .set(USERS.DISPLAY_NAME, p[1])
                            .set(USERS.PASSWORD_HASH, hash)
                            .set(USERS.QR_TOKEN, token)
                            .returning(USERS.ID).fetchOne().get(USERS.ID);
                    ids.add(uid);
                    System.out.println(p[0] + "  QR login: " + baseUrl + "/qr?t=" + token);
                }

                long gid = tx.insertInto(CONVERSATIONS)
                        .set(CONVERSATIONS.GAME_SESSION_ID, sid)
                        .set(CONVERSATIONS.TYPE, "group")
                        .set(CONVERSATIONS.TITLE, "Team")
                        .returning(CONVERSATIONS.ID).fetchOne().get(CONVERSATIONS.ID);
                for (long uid : ids) {
                    tx.insertInto(CONVERSATION_MEMBERS)
                            .set(CONVERSATION_MEMBERS.CONVERSATION_ID, gid)
                            .set(CONVERSATION_MEMBERS.USER_ID, uid)
                            .set(CONVERSATION_MEMBERS.GAME_SESSION_ID, sid)
                            .execute();
                }
            });
            System.out.println("Created game session '" + code + "' (active). Login: code " + code
                    + ", users alice/bob/carol, password demo1234");
        }
    }
}
