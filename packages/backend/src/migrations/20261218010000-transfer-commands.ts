import { QueryInterface } from 'sequelize';

// Keep the key even if either transaction is later removed. No request body,
// account snapshot or serialized transaction is retained here.
module.exports = {
  up: async (queryInterface: QueryInterface) => {
    await queryInterface.sequelize.query(`
      CREATE TABLE "TransferCommands" (
        actor INTEGER NOT NULL REFERENCES "Users"(id) ON DELETE CASCADE,
        command UUID NOT NULL,
        intent CHAR(64) NOT NULL,
        debit UUID,
        credit UUID,
        receipt CHAR(64),
        PRIMARY KEY (actor, command),
        CHECK ((debit IS NULL AND credit IS NULL AND receipt IS NULL) OR
               (debit IS NOT NULL AND credit IS NOT NULL AND debit <> credit AND receipt IS NOT NULL))
      )
    `);
  },
  down: async (queryInterface: QueryInterface) => {
    // Never silently erase the retry barrier for committed requests.
    await queryInterface.sequelize.query(`
      DO $$ BEGIN
        LOCK TABLE "TransferCommands" IN ACCESS EXCLUSIVE MODE;
        IF EXISTS (SELECT 1 FROM "TransferCommands") THEN
          RAISE EXCEPTION 'Transfer command history is still in use';
        END IF;
        DROP TABLE "TransferCommands";
      END $$
    `);
  },
};
