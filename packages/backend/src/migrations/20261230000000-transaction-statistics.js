'use strict';

// The reporting flag never changes the real_transactions balance view.
module.exports = {
  async up(queryInterface) {
    await queryInterface.sequelize.query(
      'ALTER TABLE "Transactions" ADD COLUMN "excludeFromStats" boolean NOT NULL DEFAULT false',
    );
  },
  async down(queryInterface) {
    await queryInterface.sequelize.transaction(async (transaction) => {
      await queryInterface.sequelize.query(
        `
        LOCK TABLE "Transactions" IN ACCESS EXCLUSIVE MODE;
        DO $$ BEGIN
          IF EXISTS (SELECT 1 FROM "Transactions" WHERE "excludeFromStats") THEN
            RAISE EXCEPTION 'Restore excluded transactions before removing reporting flags';
          END IF;
        END $$;
        ALTER TABLE "Transactions" DROP COLUMN "excludeFromStats";
      `,
        { transaction },
      );
    });
  },
};
