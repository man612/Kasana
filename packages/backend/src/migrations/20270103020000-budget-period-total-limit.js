'use strict';

module.exports = {
  async up(queryInterface) {
    await queryInterface.sequelize.query(
      `ALTER TABLE "BudgetPeriods"
        ADD COLUMN "totalLimit" bigint CHECK ("totalLimit" > 0)`,
    );
  },
  async down(queryInterface) {
    await queryInterface.removeColumn('BudgetPeriods', 'totalLimit');
  },
};
