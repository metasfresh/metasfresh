-- Run mode: SWING_CLIENT

-- Element: IsEInvoiceRecipeint
-- 2026-12-07T10:05:16.240Z
UPDATE AD_Element_Trl SET IsTranslated='Y', Name='Erhält E-Rechnung', PrintName='Erhält E-Rechnung',Updated=TO_TIMESTAMP('2026-12-07 10:05:16.240000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=584062 AND AD_Language='de_DE'
;

-- 2026-12-07T10:05:16.298Z
UPDATE AD_Element base SET Name=trl.Name, PrintName=trl.PrintName, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='de_DE' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:05:32.818Z
/* DDL */  select update_ad_element_on_ad_element_trl_update(584062,'de_DE')
;

-- 2026-12-07T10:05:32.891Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(584062,'de_DE')
;

-- Element: IsEInvoiceRecipeint
-- 2026-12-07T10:06:09.605Z
UPDATE AD_Element_Trl SET IsTranslated='Y', Name='Erhält E-Rechnung', PrintName='Erhält E-Rechnung',Updated=TO_TIMESTAMP('2026-12-07 10:06:09.605000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=584062 AND AD_Language='de_CH'
;

-- 2026-12-07T10:06:09.713Z
UPDATE AD_Element base SET Name=trl.Name, PrintName=trl.PrintName, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='de_CH' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:06:21.832Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(584062,'de_CH')
;

-- Element: IsEInvoiceRecipeint
-- 2026-12-07T10:08:03.595Z
UPDATE AD_Element_Trl SET Name='E-Invoice Receipient', PrintName='E-Invoice Receipient',Updated=TO_TIMESTAMP('2026-12-07 10:08:03.595000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=584062 AND AD_Language='en_US'
;

-- 2026-12-07T10:08:03.648Z
UPDATE AD_Element base SET Name=trl.Name, PrintName=trl.PrintName, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='en_US' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:08:18.115Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(584062,'en_US')
;

-- Element: EInvoice_BuyerReference
-- 2026-12-07T10:15:37.779Z
UPDATE AD_Element_Trl SET Description='Adressierungsnummer im Kontext der elektronischen Rechnung (E-Rechnung)',Updated=TO_TIMESTAMP('2026-12-07 10:15:37.778000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=584063 AND AD_Language='de_DE'
;

-- 2026-12-07T10:15:37.835Z
UPDATE AD_Element base SET Description=trl.Description, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='de_DE' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:15:43.969Z
/* DDL */  select update_ad_element_on_ad_element_trl_update(584063,'de_DE')
;

-- 2026-12-07T10:15:44.021Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(584063,'de_DE')
;

-- Element: EInvoice_BuyerReference
-- 2026-12-07T10:16:09.628Z
UPDATE AD_Element_Trl SET Description='Adressierungsnummer im Kontext der elektronischen Rechnung (E-Rechnung)',Updated=TO_TIMESTAMP('2026-12-07 10:16:09.628000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=584063 AND AD_Language='de_CH'
;

-- 2026-12-07T10:16:09.683Z
UPDATE AD_Element base SET Description=trl.Description, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='de_CH' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:16:13.740Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(584063,'de_CH')
;

-- Element: EN16931VATCategory
-- 2026-12-07T10:22:24.783Z
UPDATE AD_Element_Trl SET Description='MwSt-Kategoriecode nach UNTDID 5305 (EN16931) für die E-Rechnung.',Updated=TO_TIMESTAMP('2026-12-07 10:22:24.783000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585031 AND AD_Language='de_DE'
;

-- 2026-12-07T10:22:24.844Z
UPDATE AD_Element base SET Description=trl.Description, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='de_DE' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:22:27.598Z
/* DDL */  select update_ad_element_on_ad_element_trl_update(585031,'de_DE')
;

-- 2026-12-07T10:22:27.654Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585031,'de_DE')
;

-- Element: EN16931VATCategory
-- 2026-12-07T10:22:52.449Z
UPDATE AD_Element_Trl SET Description='MwSt-Kategoriecode nach UNTDID 5305 (EN16931) für die E-Rechnung.',Updated=TO_TIMESTAMP('2026-12-07 10:22:52.449000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585031 AND AD_Language='de_CH'
;

-- 2026-12-07T10:22:52.501Z
UPDATE AD_Element base SET Description=trl.Description, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='de_CH' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:22:54.956Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585031,'de_CH')
;

-- Element: EN16931VATCategory
-- 2026-12-07T10:23:15.346Z
UPDATE AD_Element_Trl SET Description='VAT category code per UNTDID 5305 (EN16931) for E-Invoicing.',Updated=TO_TIMESTAMP('2026-12-07 10:23:15.345000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585031 AND AD_Language='en_US'
;

-- 2026-12-07T10:23:15.400Z
UPDATE AD_Element base SET Description=trl.Description, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='en_US' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:23:17.441Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585031,'en_US')
;

-- Element: EN16931VATCategory
-- 2026-12-07T10:23:36.535Z
UPDATE AD_Element_Trl SET Description='MwSt-Kategoriecode nach UNTDID 5305 (EN16931) für die E-Rechnung.',Updated=TO_TIMESTAMP('2026-12-07 10:23:36.535000','YYYY-MM-DD HH24:MI:SS.US')::timestamp without time zone AT TIME ZONE 'UTC',UpdatedBy=100 WHERE AD_Element_ID=585031 AND AD_Language='fr_CH'
;

-- 2026-12-07T10:23:36.589Z
UPDATE AD_Element base SET Description=trl.Description, Updated=trl.Updated, UpdatedBy=trl.UpdatedBy FROM AD_Element_Trl trl  WHERE trl.AD_Element_ID=base.AD_Element_ID AND trl.AD_Language='fr_CH' AND trl.AD_Language=getBaseLanguage()
;

-- 2026-12-07T10:23:38.589Z
/* DDL */  select update_TRL_Tables_On_AD_Element_TRL_Update(585031,'fr_CH')
;

