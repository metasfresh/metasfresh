-- Run mode: SWING_CLIENT

-- Process: Customer_Product_Statistics(de.metas.report.jasper.client.process.JasperReportStarter)
-- ParameterName: DateFrom
-- 2026-12-01T16:55:26.624Z
INSERT INTO AD_Process_Para (AD_Client_ID,AD_Element_ID,AD_Org_ID,AD_Process_ID,AD_Process_Para_ID,AD_Reference_ID,ColumnName,Created,CreatedBy,Description,EntityType,FieldLength,Help,IsActive,IsAutocomplete,IsCentrallyMaintained,IsEncrypted,IsMandatory,IsRange,Name,SeqNo,ShowInactiveValues,Updated,UpdatedBy) VALUES (0,1581,0,585691,543376,15,'DateFrom',TO_TIMESTAMP('2026-12-01 16:55:25.201000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Startdatum eines Abschnittes','D',0,'Datum von bezeichnet das Startdatum eines Abschnittes','Y','N','Y','N','N','N','Datum von',50,'N',TO_TIMESTAMP('2026-12-01 16:55:25.201000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-01T16:55:26.833Z
INSERT INTO AD_Process_Para_Trl (AD_Language,AD_Process_Para_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Process_Para_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Process_Para t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Process_Para_ID=543376 AND NOT EXISTS (SELECT 1 FROM AD_Process_Para_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Process_Para_ID=t.AD_Process_Para_ID)
;

-- 2026-12-01T16:55:27.084Z
/* DDL */  select update_Process_Para_Translation_From_AD_Element(1581)
;

-- Process: Customer_Product_Statistics(de.metas.report.jasper.client.process.JasperReportStarter)
-- ParameterName: DateTo
-- 2026-12-01T16:56:47.712Z
INSERT INTO AD_Process_Para (AD_Client_ID,AD_Element_ID,AD_Org_ID,AD_Process_ID,AD_Process_Para_ID,AD_Reference_ID,ColumnName,Created,CreatedBy,Description,EntityType,FieldLength,Help,IsActive,IsAutocomplete,IsCentrallyMaintained,IsEncrypted,IsMandatory,IsRange,Name,SeqNo,ShowInactiveValues,Updated,UpdatedBy) VALUES (0,1582,0,585691,543377,15,'DateTo',TO_TIMESTAMP('2026-12-01 16:56:46.329000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100,'Enddatum eines Abschnittes','D',0,'Datum bis bezeichnet das Enddatum eines Abschnittes (inklusiv)','Y','N','Y','N','N','N','Datum bis',60,'N',TO_TIMESTAMP('2026-12-01 16:56:46.329000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',100)
;

-- 2026-12-01T16:56:47.917Z
INSERT INTO AD_Process_Para_Trl (AD_Language,AD_Process_Para_ID, Description,Help,Name, IsTranslated,AD_Client_ID,AD_Org_ID,Created,Createdby,Updated,UpdatedBy,IsActive) SELECT l.AD_Language, t.AD_Process_Para_ID, t.Description,t.Help,t.Name, 'N',t.AD_Client_ID,t.AD_Org_ID,t.Created,t.Createdby,t.Updated,t.UpdatedBy,'Y' FROM AD_Language l, AD_Process_Para t WHERE l.IsActive='Y'AND (l.IsSystemLanguage='Y' OR l.IsBaseLanguage='Y') AND t.AD_Process_Para_ID=543377 AND NOT EXISTS (SELECT 1 FROM AD_Process_Para_Trl tt WHERE tt.AD_Language=l.AD_Language AND tt.AD_Process_Para_ID=t.AD_Process_Para_ID)
;

-- 2026-12-01T16:56:48.121Z
/* DDL */  select update_Process_Para_Translation_From_AD_Element(1582)
;

-- Value: Customer_Product_Statistics
-- Classname: de.metas.report.jasper.client.process.JasperReportStarter
-- JasperReport: @PREFIX@de/metas/reports/customer_product_statistics_year_comparison/report.jasper
-- 2026-12-01T16:58:50.291Z
UPDATE AD_Process SET Description='Monatliche Mengen und Umsätze je Debitor und Artikel im Vergleich zum Vorjahr, mit Abweichung in Prozent.', Help='Der Bericht zeigt je Debitor (Rechnungsempfänger) und Artikel die Mengen und Umsätze der zwölf Perioden eines Geschäftsjahres und stellt sie den Werten des Vorjahres gegenüber. Je Periode wird die Abweichung zum Vorjahr in Prozent ausgewiesen.

Umsätze: gebuchte Erlöse aus abgeschlossenen Ausgangsrechnungen (Buchhaltung), in der Währung des Buchführungsschemas.
Mengen: abgeschlossene Lieferungen an Kunden abzüglich Kundenrücklieferungen.
Verpackungsmaterial wird nicht berücksichtigt.
Der Saldo im Kopf ist der offene Posten-Saldo des Debitors zum Ausführungsdatum.

Filter:
- Organisation (Pflicht)
- Geschäftsjahr: legt die Perioden fest. Ist es leer, wird es aus "Datum von" bzw. "Datum bis" ermittelt.
- Datum von / Datum bis: grenzt den Zeitraum innerhalb des Geschäftsjahres ein. Das Vorjahr wird mit demselben Zeitraum, um ein Jahr zurückversetzt, verglichen.
- Artikel, Geschäftspartner: optional.

Ohne Geschäftsjahr muss der Zeitraum innerhalb eines Geschäftsjahres liegen. Es muss entweder ein Geschäftsjahr oder ein Datum angegeben werden.',Updated=TO_TIMESTAMP('2026-12-01 16:58:49.267000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Process_ID=585691
;

-- 2026-12-01T16:58:50.487Z
UPDATE AD_Process_Trl trl SET Description='Monatliche Mengen und Umsätze je Debitor und Artikel im Vergleich zum Vorjahr, mit Abweichung in Prozent.',Help='Der Bericht zeigt je Debitor (Rechnungsempfänger) und Artikel die Mengen und Umsätze der zwölf Perioden eines Geschäftsjahres und stellt sie den Werten des Vorjahres gegenüber. Je Periode wird die Abweichung zum Vorjahr in Prozent ausgewiesen.

Umsätze: gebuchte Erlöse aus abgeschlossenen Ausgangsrechnungen (Buchhaltung), in der Währung des Buchführungsschemas.
Mengen: abgeschlossene Lieferungen an Kunden abzüglich Kundenrücklieferungen.
Verpackungsmaterial wird nicht berücksichtigt.
Der Saldo im Kopf ist der offene Posten-Saldo des Debitors zum Ausführungsdatum.

Filter:
- Organisation (Pflicht)
- Geschäftsjahr: legt die Perioden fest. Ist es leer, wird es aus "Datum von" bzw. "Datum bis" ermittelt.
- Datum von / Datum bis: grenzt den Zeitraum innerhalb des Geschäftsjahres ein. Das Vorjahr wird mit demselben Zeitraum, um ein Jahr zurückversetzt, verglichen.
- Artikel, Geschäftspartner: optional.

Ohne Geschäftsjahr muss der Zeitraum innerhalb eines Geschäftsjahres liegen. Es muss entweder ein Geschäftsjahr oder ein Datum angegeben werden.' WHERE AD_Process_ID=585691 AND AD_Language='de_DE'
;

-- Name: Debitor/Artikel Statistik lang
-- Action Type: R
-- Report: Customer_Product_Statistics(de.metas.report.jasper.client.process.JasperReportStarter)
-- 2026-12-01T16:58:51.290Z
UPDATE AD_Menu SET Description='Monatliche Mengen und Umsätze je Debitor und Artikel im Vergleich zum Vorjahr, mit Abweichung in Prozent.', IsActive='Y', Name='Debitor/Artikel Statistik lang',Updated=TO_TIMESTAMP('2026-12-01 16:58:51.290000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Menu_ID=542372
;

-- 2026-12-01T16:58:51.506Z
UPDATE AD_Menu_Trl trl SET Description='Monatliche Mengen und Umsätze je Debitor und Artikel im Vergleich zum Vorjahr, mit Abweichung in Prozent.' WHERE AD_Menu_ID=542372 AND AD_Language='de_DE'
;

-- Process: Customer_Product_Statistics(de.metas.report.jasper.client.process.JasperReportStarter)
-- 2026-12-01T16:59:36.151Z
UPDATE AD_Process_Trl SET Description='Monthly quantities and revenue per customer and product compared with the previous year, including deviation in percent.', Help='The report shows, per customer (bill-to partner) and product, the quantities and revenue for the twelve periods of a fiscal year and compares them with the previous year. For each period, the deviation from the previous year is shown in percent.

Revenue: posted revenue from completed sales invoices (accounting), in the currency of the accounting schema.
Quantities: completed customer shipments minus customer returns.
Packaging material is excluded.
The balance in the header is the customer''s open-item balance as of the run date.

Filters:
- Organization (mandatory)
- Fiscal year: defines the periods. If empty, it is derived from "Date from" or "Date to".
- Date from / Date to: narrows the range within the fiscal year. The previous year is compared using the same range, shifted back one year.
- Product, Business partner: optional.

Without a fiscal year, the date range must lie within a single fiscal year. Either a fiscal year or a date must be given.', IsTranslated='Y',Updated=TO_TIMESTAMP('2026-12-01 16:59:36.151000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Language='en_US' AND AD_Process_ID=585691
;

-- 2026-12-01T16:59:36.340Z
UPDATE AD_Process base SET Description=trl.Description, Help=trl.Help, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Process_Trl trl  WHERE trl.AD_Process_ID=base.AD_Process_ID AND trl.AD_Language='en_US' AND trl.AD_Language=getBaseLanguage()
;

