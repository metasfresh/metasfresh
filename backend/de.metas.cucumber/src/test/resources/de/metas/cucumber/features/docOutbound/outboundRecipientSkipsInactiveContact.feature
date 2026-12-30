@from:cucumber
@allure.label.epic:E0280_Document_and_Email_Management
@allure.label.feature:F00580_Outbound_Emails
@ghActions:run_on_executor2
Feature: Outbound documents are never addressed to an inactive contact
  A partner has one location without an e-mail and several contacts.
  The alphabetically first contact is inactive, another one is active.
  The outgoing-document log must name the active contact as the e-mail recipient.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2026-01-12T09:00:00+01:00[Europe/Berlin]
    And set sys config boolean value false for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    # the dunning letter is archived through the real report engine (a mocked report yields no valid PDF)
    And temporarily set sys config boolean value false for sys config 'de.metas.report.jasper.IsMockReportService'
    And temporarily set sys config String value 'de.metas.report.server.LocalReportServer' for sys config 'de.metas.report.jasper.client.JRServerClass'
    And reset all cache
    And metasfresh contains M_Warehouse:
      | M_Warehouse_ID |
      | warehouse      |
    And metasfresh contains M_Products:
      | Identifier |
      | product    |
    And metasfresh contains single line completed inventories
      | M_Inventory_ID | M_Warehouse_ID | MovementDate | M_Product_ID | QtyCount | QtyBook |
      | stock          | warehouse      | 2026-01-12   | product      | 10 PCE   | 0 PCE   |
    And metasfresh contains M_PricingSystems
      | Identifier |
      | ps         |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID | OPT.C_Country.CountryCode | C_Currency.ISO_Code | Name      | SOTrx | IsTaxIncluded | PricePrecision |
      | priceList  | ps                 | DE                        | EUR                 | priceList | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier    | M_PriceList_ID | Name          | ValidFrom  |
      | priceListVers | priceList      | priceListVers | 2020-01-01 |
    And metasfresh contains M_ProductPrices
      | Identifier   | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_TaxCategory_ID.InternalName | C_UOM_ID.X12DE355 |
      | productPrice | priceListVers          | product      | 10.0     | Normal                        | PCE               |
    And metasfresh contains C_BPartners without locations:
      | Identifier | IsVendor | IsCustomer | M_PricingSystem_ID |
      | customer   | N        | Y          | ps                 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier       | C_BPartner_ID | IsShipToDefault | IsBillToDefault |
      | customerLocation | customer      | Y               | Y               |
    And metasfresh contains AD_Users:
      | Identifier                   | C_BPartner_ID | C_BPartner_Location_ID | EMail                                     | IsActive |
      | contactA_inactive            | customer      | customerLocation       | contactA_inactive@contact.test            | N        |
      | contactB_active              | customer      | customerLocation       | contactB_active@contact.test              | Y        |
      | contactC_inactive            | customer      | customerLocation       | contactC_inactive@contact.test            | N        |
      | contactD_inactive            | customer      | customerLocation       | contactD_inactive@contact.test            | N        |
      | contactE_inactive_noLocation | customer      |                        | contactE_inactive_noLocation@contact.test | N        |


  # ##########################################################################
  # Dunning letter
  # ##########################################################################
  @Id:S33510_TC1
  Scenario: Dunning letter of a partner whose alphabetically first contact is inactive is addressed to the active contact
    Given metasfresh contains C_Dunning:
      | Identifier |
      | dunning    |
    And metasfresh contains C_DunningLevel:
      | Identifier   | C_Dunning_ID | DaysAfterDue |
      | dunningLevel | dunning      | 0            |
    And update C_BPartner:
      | Identifier | C_Dunning_ID |
      | customer   | dunning      |
    And metasfresh contains C_PaymentTerm
      | Identifier | NetDays |
      | pt_net0    | 0       |
    And metasfresh contains C_Invoice:
      | Identifier | C_BPartner_ID | PaymentRule | C_DocTypeTarget_ID.Name | DateInvoiced | IsSOTrx | C_Currency.ISO_Code | C_PaymentTerm_ID |
      | invoice    | customer      | B           | Ausgangsrechnung        | 2021-04-08   | true    | EUR                 | pt_net0          |
    And metasfresh contains C_InvoiceLines
      | C_Invoice_ID | M_Product_ID | QtyInvoiced |
      | invoice      | product      | 1 PCE       |
    And the invoice identified by invoice is completed
    And invoke "C_Dunning_Candidate_Create" process:
      | C_DunningLevel_ID | DunningDate |
      | dunningLevel      | 2022-09-29  |
    And after not more than 60s, locate C_Dunning_Candidate:
      | Identifier       | TableName | Record_ID |
      | dunningCandidate | C_Invoice | invoice   |
    When invoke "C_Dunning_Candidate_Process" process:
      | Identifier | C_Dunning_Candidate_ID | AutoProcess |
      | dunningDoc | dunningCandidate       | true        |
    Then after not more than 60s validate C_Doc_Outbound_Log:
      | C_Doc_Outbound_Log_ID | Record_ID  | AD_Table.Name | CurrentEMailRecipient_ID | CurrentEMailAddress          |
      | dunningLog            | dunningDoc | C_DunningDoc  | contactB_active          | contactB_active@contact.test |


  # ##########################################################################
  # Delivery note
  # ##########################################################################
  @Id:S33510_TC2
  Scenario: Delivery note of a partner whose alphabetically first contact is inactive is addressed to the active contact
    Given metasfresh contains C_BP_PrintFormat:
      | C_BPartner_ID | IsDropShip | IsAutoPrint |
      | customer      | false      | true        |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order      | true    | customer      | 2026-01-12  | customerLocation       | warehouse      |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute | M_Warehouse_ID |
      | schedule   | orderLine      | N             | warehouse      |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID | QuantityType | IsCompleteShipments | IsShipToday |
      | schedule              | D            | false               | false       |
    And after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | schedule              | shipment   |
    When the shipment identified by shipment is completed
    Then after not more than 60s validate C_Doc_Outbound_Log:
      | C_Doc_Outbound_Log_ID | Record_ID | AD_Table.Name | CurrentEMailRecipient_ID | CurrentEMailAddress          |
      | shipmentLog           | shipment  | M_InOut       | contactB_active          | contactB_active@contact.test |


  # ##########################################################################
  # Contact deactivated after the order
  # ##########################################################################
  @Id:S33510_TC3c
  Scenario: A contact deactivated after the order stays on the delivery note but receives no mail
    Given metasfresh contains AD_Users:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | EMail                 | IsActive |
      | contactX   | customer      | customerLocation       | contactX@contact.test | Y        |
    And metasfresh contains C_BP_PrintFormat:
      | C_BPartner_ID | IsDropShip | IsAutoPrint |
      | customer      | false      | true        |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID | AD_User_ID |
      | order      | true    | customer      | 2026-01-12  | customerLocation       | warehouse      | contactX   |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And update AD_User:
      | AD_User_ID | IsActive |
      | contactX   | N        |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute | M_Warehouse_ID |
      | schedule   | orderLine      | N             | warehouse      |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID | QuantityType | IsCompleteShipments | IsShipToday |
      | schedule              | D            | false               | false       |
    And after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | schedule              | shipment   |
    When the shipment identified by shipment is completed
    Then validate the created shipments
      | M_InOut_ID | AD_User_ID |
      | shipment   | contactX   |
    And after not more than 60s validate C_Doc_Outbound_Log:
      | C_Doc_Outbound_Log_ID | Record_ID | AD_Table.Name | CurrentEMailRecipient_ID | CurrentEMailAddress          |
      | shipmentLog           | shipment  | M_InOut       | contactB_active          | contactB_active@contact.test |
