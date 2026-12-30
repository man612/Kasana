'use strict';

module.exports = {
  async up(queryInterface) {
    await queryInterface.sequelize.query(`
      ALTER TABLE "BudgetPlans" ADD COLUMN "zone" varchar(4)
        CHECK ("zone" IN ('WIB','WITA','WIT'));
      UPDATE "BudgetPlans" SET "zone" = 'WIB' WHERE "currencyCode" = 'IDR';
    `);
  },
  async down(queryInterface) {
    await queryInterface.sequelize.query('ALTER TABLE "BudgetPlans" DROP COLUMN "zone"');
  },
};
