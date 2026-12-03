-- backend/de.metas.acct.base/src/main/sql/postgresql/ddl/functions/isCalendarYearStart.sql
DROP FUNCTION IF EXISTS de_metas_acct.isCalendarYearStart(p_date date, p_c_acctschema_id numeric, p_ad_org_id numeric)
;

CREATE OR REPLACE FUNCTION de_metas_acct.isCalendarYearStart(p_date            date,
                                                             p_c_acctschema_id numeric,
                                                             p_ad_org_id       numeric)
    RETURNS boolean
AS
$$
WITH calendar AS
         (
             -- client fallback: client of the org, or of the accounting schema when no org is given
             -- (equivalent to MPeriod.getC_Calendar_ID's context client when the report runs in the org's client)
             SELECT coalesce(
                            (SELECT oi.c_calendar_id
                             FROM ad_orginfo oi
                             WHERE oi.ad_org_id = p_ad_org_id
                               AND p_ad_org_id > 0
                               AND oi.c_calendar_id > 0),
                            (SELECT ci.c_calendar_id
                             FROM ad_clientinfo ci
                             WHERE ci.ad_client_id = CASE
                                                         WHEN p_ad_org_id > 0
                                                             THEN (SELECT o.ad_client_id FROM ad_org o WHERE o.ad_org_id = p_ad_org_id)
                                                             ELSE (SELECT s.ad_client_id FROM c_acctschema s WHERE s.c_acctschema_id = p_c_acctschema_id)
                                                     END)
                    ) AS c_calendar_id
         ),
     yearOfDate AS
         (
             SELECT DISTINCT p.c_year_id
             FROM c_period p
                      INNER JOIN c_year y ON y.c_year_id = p.c_year_id
                      INNER JOIN calendar c ON c.c_calendar_id = y.c_calendar_id
             WHERE p.isactive = 'Y'
               AND p.periodtype = 'S'
               AND p.startdate::date <= p_date
               AND p.enddate::date >= p_date
         )
SELECT CASE
           WHEN p_date <> date_trunc('year', p_date)::date THEN FALSE
           ELSE EXISTS(SELECT 1
                       FROM yearOfDate yd
                       WHERE p_date = (SELECT min(p.startdate::date)
                                       FROM c_period p
                                       WHERE p.c_year_id = yd.c_year_id
                                         AND p.isactive = 'Y'
                                         AND p.periodtype = 'S'))
       END
$$
    LANGUAGE sql STABLE;

COMMENT ON FUNCTION de_metas_acct.isCalendarYearStart(date, numeric, numeric) IS
    'True only if p_date is 1 January and the first day of the business year (earliest active standard period) of the calendar that applies to the org (AD_OrgInfo.C_Calendar_ID, else the client calendar). False for non-calendar business years and when no such year exists.';
