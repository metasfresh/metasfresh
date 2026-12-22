-- IDs allocated from idserver.metas.de (central ID server): AD_MigrationScript 584215 (file prefix) /*From ID Server*/
-- Connect-Transport: the tour instance of a run carries the run's real delivery date, no longer the run date.
-- Repairs dev / test databases where the run's tour instance was keyed by the run date. The run of an instance is the one of its earliest
-- CT_Send (lowest CT_Send_ID), the rule of CTTourInstanceRepository#getRunOfTourInstance. Matches no row on a database without
-- Connect-Transport runs.
--
-- M_Tour_Instance.DeliveryDate is a timestamptz written by the application as midnight of the date in the JVM time zone, while CT_Send's
-- dates are timestamps without time zone. So the instance is moved by whole days (delivery date - run date) and keeps its own time of day;
-- copying CT_Send.DeliveryDate would store midnight in the database session's zone, which the application does not find.
-- An instance is still keyed by the run date if its own local date (its instant + 12 h, in UTC: the local date for any offset between
-- -12 h and +12 h) is the run date: only those are moved, so the script is idempotent.

SELECT backup_table('m_tour_instance', '_ct_run_delivery_date');

UPDATE M_Tour_Instance ti
SET DeliveryDate = ti.DeliveryDate + (s.DeliveryDate::date - s.CT_RunDate::date) * INTERVAL '1 day',
    Updated      = now(),
    UpdatedBy    = 99
FROM (SELECT DISTINCT ON (M_Tour_Instance_ID) M_Tour_Instance_ID, CT_RunDate, DeliveryDate
      FROM CT_Send
      WHERE M_Tour_Instance_ID IS NOT NULL
      ORDER BY M_Tour_Instance_ID, CT_Send_ID) s
WHERE s.M_Tour_Instance_ID = ti.M_Tour_Instance_ID
  AND s.CT_RunDate IS NOT NULL
  AND s.DeliveryDate IS NOT NULL
  AND s.DeliveryDate::date <> s.CT_RunDate::date
  AND ((ti.DeliveryDate AT TIME ZONE 'UTC') + INTERVAL '12 hours')::date = s.CT_RunDate::date
;
