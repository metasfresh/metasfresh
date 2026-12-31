-- Continue the default calendar (C_Calendar_ID=1000000) with monthly C_Periods (incl. C_Period_Trl and C_PeriodControl)
-- until every fiscal year that touches calendar year 2028 is complete.
--
-- Works for fiscal years that start in any month: the calendar's last existing period is taken as the starting point,
-- e.g. Jan-Dec years get Jan.-28 .. Dez.-28 in C_Year 2028; Jul-Jun years (FiscalYear 2027 = Jul 2027 - Jun 2028) get FiscalYear 2028 = Jul 2028 - Jun 2029.
--
-- * Can run more than once: when the periods already exist, nothing is done.
-- * An incomplete last fiscal year (highest PeriodNo below 12) is filled up first.
-- * Deactivated periods count as existing: they are neither replaced nor reactivated, and their PeriodNo is not used again.
-- * A new C_Year gets FiscalYear = previous FiscalYear + 1; an existing C_Year with that FiscalYear is reused.
-- * One C_PeriodControl per distinct DocBaseType of the client's active C_DocTypes.
-- * Does nothing if the calendar has no periods, if its last period is not a whole calendar month, or if the last FiscalYear is not numeric.
-- * Raises a warning if 2028 is not completely covered by active periods afterwards.
-- * Reminder: extend to 2029 in December 2027.

DO
$$
    DECLARE
        c_TargetDate CONSTANT date      := make_date(2028, 12, 31);
        c_ClientID   CONSTANT numeric   := 1000000;
        c_CalendarID CONSTANT numeric   := 1000000;
        c_Timestamp  CONSTANT timestamp := TO_TIMESTAMP('2026-12-02 12:00:00', 'YYYY-MM-DD HH24:MI:SS');
        c_MonthNames CONSTANT varchar[] := ARRAY ['Jan.', 'Feb.', 'März', 'Apr.', 'Mai', 'Juni', 'Juli', 'Aug.', 'Sept.', 'Okt.', 'Nov.', 'Dez.'];
        v_LastPeriod          record;
        v_YearID              numeric;
        v_FiscalYear          integer;
        v_PeriodNo            integer; -- highest PeriodNo the current fiscal year has so far
        v_StartDate           date;
        v_EndDate             date;
        v_PeriodID            numeric;
        v_CreatedCount        integer   := 0;
        v_CoveredMonths       integer;
    BEGIN
        SELECT p.StartDate::date AS StartDate, p.EndDate::date AS EndDate, y.C_Year_ID, y.FiscalYear
        INTO v_LastPeriod
        FROM C_Period p
                 JOIN C_Year y ON y.C_Year_ID = p.C_Year_ID
        WHERE y.C_Calendar_ID = c_CalendarID
          AND p.PeriodType = 'S'
        ORDER BY p.EndDate DESC, p.StartDate
        LIMIT 1;

        IF NOT FOUND THEN
            RAISE WARNING 'C_Calendar_ID=% has no periods; nothing to do', c_CalendarID;
            RETURN;
        END IF;

        IF EXTRACT(DAY FROM v_LastPeriod.StartDate) <> 1
            OR v_LastPeriod.EndDate <> (v_LastPeriod.StartDate + INTERVAL '1 month - 1 day')::date THEN
            RAISE WARNING 'Last period of C_Calendar_ID=% (% - %) is not a whole calendar month; nothing to do', c_CalendarID, v_LastPeriod.StartDate, v_LastPeriod.EndDate;
            RETURN;
        END IF;

        IF v_LastPeriod.FiscalYear !~ '^\d{4}$' THEN
            RAISE WARNING 'FiscalYear "%" of C_Calendar_ID=% is not numeric; nothing to do', v_LastPeriod.FiscalYear, c_CalendarID;
            RETURN;
        END IF;

        v_YearID := v_LastPeriod.C_Year_ID;
        v_FiscalYear := v_LastPeriod.FiscalYear::integer;
        v_EndDate := v_LastPeriod.EndDate;
        SELECT MAX(PeriodNo) INTO v_PeriodNo FROM C_Period WHERE C_Year_ID = v_YearID AND PeriodType = 'S';

        -- continue until we are past the target date AND the current fiscal year is complete
        WHILE v_EndDate < c_TargetDate OR v_PeriodNo < 12
            LOOP
                IF v_PeriodNo >= 12 THEN -- start the next fiscal year
                    v_FiscalYear := v_FiscalYear + 1;
                    v_PeriodNo := 0;

                    SELECT C_Year_ID INTO v_YearID FROM C_Year WHERE C_Calendar_ID = c_CalendarID AND FiscalYear = v_FiscalYear::varchar;
                    IF v_YearID IS NULL THEN
                        v_YearID := nextval('c_year_seq');
                        INSERT INTO C_Year (AD_Client_ID, AD_Org_ID, C_Calendar_ID, C_Year_ID, Created, CreatedBy, FiscalYear, IsActive, Processing, Updated, UpdatedBy)
                        VALUES (c_ClientID, 0, c_CalendarID, v_YearID, c_Timestamp, 100, v_FiscalYear::varchar, 'Y', 'N', c_Timestamp, 100);
                        RAISE NOTICE 'Created C_Year_ID=% with FiscalYear=%', v_YearID, v_FiscalYear;
                    END IF;
                END IF;

                v_PeriodNo := v_PeriodNo + 1;
                v_StartDate := v_EndDate + 1;
                v_EndDate := (v_StartDate + INTERVAL '1 month - 1 day')::date;
                v_PeriodID := nextval('c_period_seq');

                INSERT INTO C_Period (AD_Client_ID, AD_Org_ID, C_Period_ID, C_Year_ID, Created, CreatedBy, EndDate, IsActive, Name, PeriodNo, PeriodType, Processing, StartDate, Updated, UpdatedBy)
                VALUES (c_ClientID, 0, v_PeriodID, v_YearID, c_Timestamp, 100, v_EndDate, 'Y',
                        c_MonthNames[EXTRACT(MONTH FROM v_StartDate)::integer] || '-' || TO_CHAR(v_StartDate, 'YY'),
                        v_PeriodNo, 'S', 'N', v_StartDate, c_Timestamp, 100);

                INSERT INTO C_Period_Trl (AD_Language, C_Period_ID, Name, IsTranslated, AD_Client_ID, AD_Org_ID, Created, CreatedBy, Updated, UpdatedBy, IsActive)
                SELECT l.AD_Language, t.C_Period_ID, t.Name, 'N', t.AD_Client_ID, t.AD_Org_ID, t.Created, t.CreatedBy, t.Updated, t.UpdatedBy, 'Y'
                FROM AD_Language l,
                     C_Period t
                WHERE l.IsActive = 'Y'
                  AND (l.IsSystemLanguage = 'Y' OR l.IsBaseLanguage = 'Y')
                  AND t.C_Period_ID = v_PeriodID
                  AND NOT EXISTS (SELECT 1 FROM C_Period_Trl tt WHERE tt.AD_Language = l.AD_Language AND tt.C_Period_ID = t.C_Period_ID);

                INSERT INTO C_PeriodControl (AD_Client_ID, AD_Org_ID, C_Period_ID, C_PeriodControl_ID, Created, CreatedBy, DocBaseType, IsActive, PeriodAction, PeriodStatus, Processing, Updated, UpdatedBy)
                SELECT c_ClientID, 0, v_PeriodID, nextval('c_periodcontrol_seq'), c_Timestamp, 100, dt.DocBaseType, 'Y', 'N', 'N', 'N', c_Timestamp, 100
                FROM (SELECT DISTINCT DocBaseType FROM C_DocType WHERE AD_Client_ID = c_ClientID AND IsActive = 'Y' AND DocBaseType IS NOT NULL) dt;

                v_CreatedCount := v_CreatedCount + 1;
            END LOOP;

        RAISE NOTICE 'Created % periods for C_Calendar_ID=%; last one ends on %', v_CreatedCount, c_CalendarID, v_EndDate;

        SELECT COUNT(DISTINCT p.StartDate)
        INTO v_CoveredMonths
        FROM C_Period p
                 JOIN C_Year y ON y.C_Year_ID = p.C_Year_ID
        WHERE y.C_Calendar_ID = c_CalendarID
          AND y.IsActive = 'Y'
          AND p.IsActive = 'Y'
          AND p.PeriodType = 'S'
          AND p.StartDate >= make_date(2028, 1, 1)
          AND p.StartDate <= c_TargetDate
          AND EXTRACT(DAY FROM p.StartDate) = 1;

        IF v_CoveredMonths < 12 THEN
            RAISE WARNING 'C_Calendar_ID=% has active periods for only % of the 12 months of 2028; please check', c_CalendarID, v_CoveredMonths;
        END IF;
    END
$$;
