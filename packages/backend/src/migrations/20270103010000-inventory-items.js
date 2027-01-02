'use strict';

module.exports = {
  async up(queryInterface) {
    await queryInterface.sequelize.transaction(async (transaction) => {
      await queryInterface.sequelize.query(
        `CREATE TABLE "InventoryItems" (
          id uuid PRIMARY KEY,
          "userId" integer NOT NULL REFERENCES "Users"(id) ON DELETE CASCADE,
          name varchar(100) NOT NULL,
          "purchaseDate" date NOT NULL,
          "purchasePrice" bigint NOT NULL CHECK ("purchasePrice" >= 0),
          value bigint NOT NULL CHECK (value >= 0),
          revision uuid NOT NULL,
          "createdAt" timestamptz NOT NULL,
          "updatedAt" timestamptz NOT NULL
        );
        CREATE INDEX inventory_items_owner_created_idx ON "InventoryItems" ("userId", "createdAt", id);
        CREATE TABLE "InventoryValuations" (
          "itemId" uuid NOT NULL REFERENCES "InventoryItems"(id) ON DELETE CASCADE,
          id uuid NOT NULL,
          "fromRevision" uuid NOT NULL,
          "before" bigint NOT NULL CHECK ("before" >= 0),
          "after" bigint NOT NULL CHECK ("after" >= 0),
          "changedAt" timestamptz NOT NULL,
          PRIMARY KEY ("itemId", id)
        );
        CREATE INDEX inventory_valuations_item_changed_idx ON "InventoryValuations" ("itemId", "changedAt", id)`,
        { transaction },
      );
    });
  },
  async down(queryInterface) {
    await queryInterface.sequelize.transaction(async (transaction) => {
      await queryInterface.dropTable('InventoryValuations', { transaction });
      await queryInterface.dropTable('InventoryItems', { transaction });
    });
  },
};
