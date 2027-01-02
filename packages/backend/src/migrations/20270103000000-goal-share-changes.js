'use strict';

module.exports = {
  async up(queryInterface) {
    await queryInterface.sequelize.transaction(async (transaction) => {
      await queryInterface.sequelize.query(
        `CREATE TABLE "GoalShareChanges" (
          id bigserial PRIMARY KEY,
          "goalId" uuid NOT NULL REFERENCES "Goals"(id) ON DELETE CASCADE,
          "changedAt" timestamptz NOT NULL DEFAULT now(),
          "before" jsonb NOT NULL CHECK (jsonb_typeof("before") = 'array'),
          "after" jsonb NOT NULL CHECK (jsonb_typeof("after") = 'array')
        )`,
        { transaction },
      );
      await queryInterface.addIndex('GoalShareChanges', ['goalId', 'id'], { transaction });
    });
  },
  async down(queryInterface) {
    await queryInterface.dropTable('GoalShareChanges');
  },
};
