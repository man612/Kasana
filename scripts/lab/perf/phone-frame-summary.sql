-- Perfetto local SQL. Android 12+, one short recording per case.
-- Only aggregate timing for the allowlisted Lajur lab identities leaves this query.
WITH eligible AS (
  SELECT p.upid, a.surface_frame_token AS token,
         MAX(a.ts + a.dur) AS actual_end
  FROM actual_frame_timeline_slice AS a JOIN process AS p ON p.upid = a.upid
  WHERE p.name IN ('id.lajur.lab', 'id.lajur.lab.profile', 'id.lajur.lab.profile.sample')
    AND a.surface_frame_token > 0 AND a.dur > 0
  GROUP BY p.upid, a.surface_frame_token
),
expected AS (
  SELECT e.upid, e.surface_frame_token AS token,
         MAX(e.ts + e.dur) AS expected_end
  FROM expected_frame_timeline_slice AS e JOIN eligible AS a
    ON e.upid = a.upid AND e.surface_frame_token = a.token
  WHERE e.dur > 0
  GROUP BY e.upid, e.surface_frame_token
  -- Distinct layers may repeat the same deadline. Ambiguous deadlines are excluded.
  HAVING MIN(e.ts + e.dur) = MAX(e.ts + e.dur)
),
matched AS (
  SELECT a.actual_end - e.expected_end AS overrun_ns
  FROM eligible AS a JOIN expected AS e USING (upid, token)
),
ranked AS (
  SELECT overrun_ns, ROW_NUMBER() OVER (ORDER BY overrun_ns) AS rank,
         COUNT(*) OVER () AS n
  FROM matched
)
SELECT (SELECT COUNT(*) FROM eligible) AS observed_app_frames,
       COUNT(*) AS matched_app_frames,
       (SELECT COUNT(*) FROM eligible) - COUNT(*) AS unmatched_or_ambiguous,
       COUNT(CASE WHEN overrun_ns > 0 THEN 1 END) AS past_deadline,
       ROUND(100.0 * COUNT(CASE WHEN overrun_ns > 0 THEN 1 END) / NULLIF(COUNT(*), 0), 2) AS past_deadline_pct,
       ROUND(MAX(CASE WHEN rank = (n * 50 + 99) / 100 THEN overrun_ns END) / 1000000.0, 3) AS p50_overrun_ms,
       ROUND(MAX(CASE WHEN rank = (n * 95 + 99) / 100 THEN overrun_ns END) / 1000000.0, 3) AS p95_overrun_ms,
       ROUND(MAX(CASE WHEN rank = (n * 99 + 99) / 100 THEN overrun_ns END) / 1000000.0, 3) AS p99_overrun_ms
FROM ranked;
