package org.chatsim.admin.repo;

import org.chatsim.admin.util.Rows;
import org.chatsim.admin.util.T;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;

import java.util.List;
import java.util.Map;

import static org.chatsim.common.jooq.Tables.ADMINS;

public final class AccountRepo {

    public record Account(long id, String username, String passwordHash) {}

    private final DSLContext dsl;

    public AccountRepo(DSLContext dsl) {
        this.dsl = dsl;
    }

    public int count() {
        return dsl.fetchCount(ADMINS);
    }

    public Account find(String username) {
        Record r = dsl.select(ADMINS.ID, ADMINS.USERNAME, ADMINS.PASSWORD_HASH).from(ADMINS)
                .where(ADMINS.USERNAME.eq(username)).fetchOne();
        return r == null ? null : new Account(r.get(ADMINS.ID), r.get(ADMINS.USERNAME), r.get(ADMINS.PASSWORD_HASH));
    }

    public Account get(long id) {
        Record r = dsl.select(ADMINS.ID, ADMINS.USERNAME, ADMINS.PASSWORD_HASH).from(ADMINS)
                .where(ADMINS.ID.eq(id)).fetchOne();
        return r == null ? null : new Account(r.get(ADMINS.ID), r.get(ADMINS.USERNAME), r.get(ADMINS.PASSWORD_HASH));
    }

    /** First-run setup: creates the account only while no admin exists. Returns the id, or null if too late. */
    public Long createFirst(String username, String hash) {
        return dsl.transactionResult(cfg -> {
            DSLContext tx = DSL.using(cfg);
            if (tx.fetchCount(ADMINS) > 0) return null;
            return tx.insertInto(ADMINS).set(ADMINS.USERNAME, username).set(ADMINS.PASSWORD_HASH, hash)
                    .returning(ADMINS.ID).fetchOne().get(ADMINS.ID);
        });
    }

    public boolean create(String username, String hash) {
        if (dsl.fetchExists(ADMINS, ADMINS.USERNAME.eq(username))) return false;
        dsl.insertInto(ADMINS).set(ADMINS.USERNAME, username).set(ADMINS.PASSWORD_HASH, hash).execute();
        return true;
    }

    public void updateHash(long id, String hash) {
        dsl.update(ADMINS).set(ADMINS.PASSWORD_HASH, hash).where(ADMINS.ID.eq(id)).execute();
    }

    public void delete(long id) {
        dsl.deleteFrom(ADMINS).where(ADMINS.ID.eq(id)).execute();
    }

    public List<Map<String, Object>> list() {
        return dsl.select(ADMINS.ID, ADMINS.USERNAME, ADMINS.CREATED_AT).from(ADMINS).orderBy(ADMINS.USERNAME)
                .fetch(r -> Rows.of("id", r.get(ADMINS.ID), "username", r.get(ADMINS.USERNAME),
                        "created", T.show(r.get(ADMINS.CREATED_AT))));
    }
}
