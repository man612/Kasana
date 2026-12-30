'use strict';

// Only opaque versions, command hashes and result IDs. No notes or serialized sessions.
module.exports = {
  async up(queryInterface) {
    await queryInterface.sequelize.transaction(async (transaction) => {
      await queryInterface.sequelize.query(
        `
        ALTER TABLE "Transactions" ADD COLUMN "reviewVersion" uuid NOT NULL DEFAULT gen_random_uuid();
        CREATE FUNCTION lajur_review_version() RETURNS trigger LANGUAGE plpgsql AS $$
        BEGIN
          NEW."reviewVersion" := gen_random_uuid();
          RETURN NEW;
        END;
        $$;
        CREATE TRIGGER lajur_rotate_review BEFORE UPDATE ON "Transactions"
        FOR EACH ROW EXECUTE FUNCTION lajur_review_version();
        CREATE TABLE "BookCommands" (
          actor integer NOT NULL REFERENCES "Users"(id) ON DELETE CASCADE,
          command uuid NOT NULL, intent char(64) NOT NULL, accounts jsonb NOT NULL,
          receipt jsonb, PRIMARY KEY (actor, command)
        );
      `,
        { transaction },
      );
    });
  },
  async down(queryInterface) {
    await queryInterface.sequelize.transaction(async (transaction) => {
      await queryInterface.sequelize.query(
        `
        DROP TABLE "BookCommands";
        DROP TRIGGER lajur_rotate_review ON "Transactions";
        DROP FUNCTION lajur_review_version();
        ALTER TABLE "Transactions" DROP COLUMN "reviewVersion";
      `,
        { transaction },
      );
    });
  },
};
