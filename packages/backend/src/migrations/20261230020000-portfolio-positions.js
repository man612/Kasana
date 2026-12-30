'use strict';

// Lajur IDR. Private snapshots never enter provider lookup, trading or cash ledgers.
module.exports = {
  async up(q) {
    await q.sequelize.query(`
    CREATE TABLE "ManualPositions" (
      "portfolioId" uuid NOT NULL REFERENCES "Portfolios"(id) ON DELETE CASCADE,
      version uuid NOT NULL, previous uuid,
      symbol varchar(20) NOT NULL, name varchar(80) NOT NULL,
      units bigint NOT NULL CHECK (units>0), cost bigint NOT NULL CHECK (cost>=0),
      price bigint NOT NULL CHECK (price>=0),
      "recordedAt" timestamptz NOT NULL DEFAULT clock_timestamp(),
      PRIMARY KEY ("portfolioId",version),
      FOREIGN KEY ("portfolioId",previous) REFERENCES "ManualPositions"("portfolioId",version),
      UNIQUE ("portfolioId", previous)
    );
    CREATE UNIQUE INDEX manual_position_origin ON "ManualPositions" ("portfolioId",symbol) WHERE previous IS NULL;
    CREATE INDEX manual_position_latest ON "ManualPositions" ("portfolioId",symbol,"recordedAt" DESC);
   `);
  },
  async down(q) {
    await q.sequelize.query(`LOCK TABLE "ManualPositions" IN ACCESS EXCLUSIVE MODE;
     DO $$ BEGIN IF EXISTS(SELECT FROM "ManualPositions") THEN RAISE EXCEPTION 'Valuations still exist'; END IF; END $$;
     DROP TABLE "ManualPositions";`);
  },
};
