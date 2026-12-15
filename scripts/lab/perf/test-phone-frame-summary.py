"""Synthetic SQLite witness for the Perfetto query (not a real trace)."""
from pathlib import Path
import sqlite3
import unittest


class FrameSummary(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.executescript("""
            CREATE TABLE process(upid INT PRIMARY KEY, name TEXT);
            INSERT INTO process VALUES (1,'id.lajur.lab.profile.sample'),(2,'unrelated.app'),
                (3,'id.lajur.lab.profile.sample');
            CREATE TABLE actual_frame_timeline_slice(upid INT, surface_frame_token INT, ts INT, dur INT);
            CREATE TABLE expected_frame_timeline_slice(upid INT, surface_frame_token INT, ts INT, dur INT);
        """)
        self.query = Path(__file__).with_name("phone-frame-summary.sql").read_text()

    def tearDown(self):
        self.db.close()

    def test_empty_is_not_a_success_percentage(self):
        self.assertEqual(self.db.execute(self.query).fetchone(), (0, 0, 0, 0, None, None, None, None))

    def test_scoped_grouping_deadline_and_missing_data(self):
        self.db.executescript("""
            INSERT INTO actual_frame_timeline_slice VALUES
                (1,10,0,10000000),(1,10,0,13000000),(1,11,0,15000000),
                (1,12,0,20000000),(1,13,0,7000000),(2,10,0,999000000),
                (1,0,0,999000000),(1,14,0,-1),(3,10,0,9000000);
            INSERT INTO expected_frame_timeline_slice VALUES
                (1,10,0,11000000),(1,10,0,11000000),(1,11,0,15000000),
                (1,13,0,6000000),(1,13,0,8000000),(2,10,0,1),(3,10,0,12000000);
        """)
        self.assertEqual(self.db.execute(self.query).fetchone(), (5, 3, 2, 1, 33.33, 0.0, 2.0, 2.0))


if __name__ == "__main__":
    unittest.main()
