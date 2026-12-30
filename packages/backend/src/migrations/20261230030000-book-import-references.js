'use strict';

module.exports = {
  async up(queryInterface) {
    await queryInterface.sequelize.query(`
      CREATE TABLE "BookImportReferences" (
        actor integer NOT NULL, command uuid NOT NULL, digest char(64) NOT NULL,
        PRIMARY KEY (actor,digest),
        FOREIGN KEY (actor,command) REFERENCES "BookCommands"(actor,command) ON DELETE CASCADE
      )`);
  },
  async down(queryInterface) {
    await queryInterface.dropTable('BookImportReferences');
  },
};
