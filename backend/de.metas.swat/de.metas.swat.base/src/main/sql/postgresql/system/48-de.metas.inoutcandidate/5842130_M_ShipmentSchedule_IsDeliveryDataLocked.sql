-- M_ShipmentSchedule: the lock of the delivery data gets a carrier-neutral name (IsCT_Locked -> IsDeliveryDataLocked,
-- message de.metas.inoutcandidate.CTLockedByFinalSend -> de.metas.inoutcandidate.DeliveryDataLocked). The data is kept.
-- IDs: AD_MigrationScript 5842130 /*From ID Server*/; AD_Element 585689, AD_Column 593925 and AD_Message 546043 are reused.
-- Idempotent.

-- 1. Physical column and its check constraint
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = 'm_shipmentschedule' AND column_name = 'isct_locked')
    THEN
        ALTER TABLE M_ShipmentSchedule RENAME COLUMN IsCT_Locked TO IsDeliveryDataLocked;
    END IF;
END
$$;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'm_shipmentschedule_isct_locked_check')
    THEN
        ALTER TABLE M_ShipmentSchedule RENAME CONSTRAINT m_shipmentschedule_isct_locked_check TO m_shipmentschedule_isdeliverydatalocked_check;
    END IF;
END
$$;

-- 2. AD_Element (+ translations)
UPDATE AD_Element
SET ColumnName='IsDeliveryDataLocked', Name='Lieferdaten gesperrt', PrintName='Lieferdaten gesperrt',
    Description='Die Lieferdaten der Lieferdisposition sind gesperrt, weil ein Transportdienstleister sie endgültig erhalten hat. Nur ein Systemvorgang (Lieferung, Schließen bei Fehlmenge) ändert sie.',
    EntityType='D', Updated=TO_TIMESTAMP('2026-12-22 16:00:01','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585689;

UPDATE AD_Element_Trl
SET Name='Lieferdaten gesperrt', PrintName='Lieferdaten gesperrt',
    Description='Die Lieferdaten der Lieferdisposition sind gesperrt, weil ein Transportdienstleister sie endgültig erhalten hat. Nur ein Systemvorgang (Lieferung, Schließen bei Fehlmenge) ändert sie.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 16:00:02','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585689 AND AD_Language IN ('de_DE','de_CH');

UPDATE AD_Element_Trl
SET Name='Delivery data locked', PrintName='Delivery data locked',
    Description='The delivery data of the shipment schedule is locked because a carrier has received it finally; only a system process (shipping, close on stock-out) changes it.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 16:00:03','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585689 AND AD_Language='en_US';

-- languages without an own translation carry a copy of the base text
UPDATE AD_Element_Trl
SET Name='Lieferdaten gesperrt', PrintName='Lieferdaten gesperrt',
    Description='Die Lieferdaten der Lieferdisposition sind gesperrt, weil ein Transportdienstleister sie endgültig erhalten hat. Nur ein Systemvorgang (Lieferung, Schließen bei Fehlmenge) ändert sie.',
    Updated=TO_TIMESTAMP('2026-12-22 16:00:04','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Element_ID=585689 AND IsTranslated='N';

-- 3. AD_Column
UPDATE AD_Column
SET ColumnName='IsDeliveryDataLocked', EntityType='D', Updated=TO_TIMESTAMP('2026-12-22 16:00:05','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Column_ID=593925;

SELECT update_TRL_Tables_On_AD_Element_TRL_Update(585689);
SELECT update_Column_Translation_From_AD_Element(585689);

-- 4. AD_Message (+ translations)
UPDATE AD_Message
SET Value='de.metas.inoutcandidate.DeliveryDataLocked', ErrorCode='DELIVERY_DATA_LOCKED',
    MsgText='Die Lieferdaten des Auftrags sind gesperrt: ein Transportdienstleister hat sie endgültig erhalten.',
    Updated=TO_TIMESTAMP('2026-12-22 16:00:06','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546043;

UPDATE AD_Message_Trl
SET MsgText='Die Lieferdaten des Auftrags sind gesperrt: ein Transportdienstleister hat sie endgültig erhalten.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 16:00:07','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546043 AND AD_Language IN ('de_DE','de_CH');

UPDATE AD_Message_Trl
SET MsgText='The delivery data of the order is locked: a carrier has received it finally.',
    IsTranslated='Y', Updated=TO_TIMESTAMP('2026-12-22 16:00:08','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546043 AND AD_Language='en_US';

UPDATE AD_Message_Trl
SET MsgText='Die Lieferdaten des Auftrags sind gesperrt: ein Transportdienstleister hat sie endgültig erhalten.',
    Updated=TO_TIMESTAMP('2026-12-22 16:00:09','YYYY-MM-DD HH24:MI:SS'), UpdatedBy=100
WHERE AD_Message_ID=546043 AND IsTranslated='N';
