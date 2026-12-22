@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport stop results - the delivery note and the proof of delivery are on the shipment of the stop
  ## The result of a delivered stop (text, signee, proof-of-delivery PDF) is posted through the feedback endpoints the poller uses. The proof of delivery and the
  ## delivery note are attached to the stop's delivery plannings and to its shipment(s); a stop whose shipment does not exist yet gets them when the shipment is completed.
  ## Run day in all scenarios: Monday 2026-11-23, cut-off 14:30, final send 14:40.

  Background:
    Given infrastructure and metasfresh are running
    And CT: all leftover Connect-Transport state is cleaned
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And set sys config boolean value true for sys config de.metas.report.jasper.IsMockReportService
    And metasfresh has date and time 2026-11-23T07:00:00+01:00[Europe/Berlin]
    And the following API_Audit_Config records are created:
      | Identifier  | SeqNo | OPT.Method | OPT.PathPrefix                       | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | wait4result | 9     | POST       | api/v2/externalsystem/externalstatus | N                     | Y                                | N                 |

    And metasfresh contains M_PricingSystems
      | Identifier |
      | ps         |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID | C_Country.CountryCode | C_Currency.ISO_Code | SOTrx |
      | pl         | ps                 | DE                    | EUR                 | true  |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | plv        | pl             |
    And metasfresh contains M_Products:
      | Identifier | WeightGross |
      | tyreA      | 12.00 KGM   |
      | tyreB      | 12.21 KGM   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | plv                    | tyreA        | 80.00    | PCE               | Normal                        |
      | plv                    | tyreB        | 90.00    | PCE               | Normal                        |

    And metasfresh contains C_BPartners without locations:
      | Identifier  | IsCustomer | M_PricingSystem_ID |
      | customer    | Y          | ps                 |
      | customer2   | Y          | ps                 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier  | C_BPartner_ID.Identifier | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1        | Postal | City        |
      | location    | customer                 | true                | true                | Musterstrasse 5 | 12345  | Musterstadt |
      | location2   | customer2                | true                | true                | Beispielweg 7   | 12346  | Musterstadt |

    And metasfresh contains M_Warehouse:
      | Identifier | CarrierPlaceId |
      | depot      | 0-55500        |
    And contains M_Shippers
      | Identifier   |
      | ctShipper    |
      | otherShipper |
    And update M_Shipper:
      | Identifier | ShipperGateway   | OrderTransmissionStartTime | OrderCutOffTime |
      | ctShipper  | connecttransport | 06:30                      | 14:30           |
    # the run tours of Connect-Transport (their tour instances are the runs) and the customer tours of the tour master: an address is sent in
    # the runs of the tour type of its customer tours, on their weekdays
    And metasfresh contains M_Tours:
      | Identifier        | TourType |
      | nightTour         | N        |
      | dayTour           | T        |
      | customerNightTour | N        |
    And CT: the run tours are nightTour (Nachttour) and dayTour (Tagtour)
    And metasfresh contains M_TourVersions:
      | Identifier          | M_Tour_ID         | ValidFrom  | IsWeekly | OnMonday | OnTuesday | OnWednesday | OnThursday | OnFriday | OnSaturday | OnSunday |
      | customerNightTourV  | customerNightTour | 2000-01-01 | Y        | Y        | Y         | Y           | Y          | Y        | Y          | Y        |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | location               | N             | 10    |
      | customerNightTourV | location2              | N             | 20    |
    And metasfresh contains M_Inventories:
      | Identifier | M_Warehouse_ID | MovementDate |
      | stock      | depot          | 2026-11-20   |
    And metasfresh contains M_InventoriesLines:
      | Identifier  | M_Inventory_ID.Identifier | M_Product_ID.Identifier | UOM.X12DE355 | QtyCount | QtyBook |
      | stock_tyreA | stock                     | tyreA                   | PCE          | 1000     | 0       |
      | stock_tyreB | stock                     | tyreB                   | PCE          | 1000     | 0       |
    And the inventory identified by stock is completed

    And metasfresh contains ExternalSystem_Config with ScriptedExportConversion
      | ExternalSystem_Config_ID | ExternalSystem_Config_ScriptedExportConversion_ID | AD_Process_OutboundData_ID.Value | TableName |
      | ctConfig                 | ctScriptedConfig                                  | CT_Send_OutboundJSON             | CT_Send   |
    And the CT scripted-export config "ctScriptedConfig" is used

  @Id:S34380_TC52
  Scenario: The proof of delivery and the delivery note of a stop are on its shipment, also when the shipment is completed after the result
  _Given two orders for two addresses of the Nachttour, both sent with the final send
  _When the shipment of the first stop is completed (loading) and then its result with a text, a signee and a PDF is posted
  _Then the shipment and the planning of the first stop carry the PDF and the delivery note
  _When the result and the PDF of the second stop are posted before its shipment exists, and the shipment is completed afterwards
  _Then the entries stay on the planning until the completion, and then the shipment carries them too
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | order2     | true    | customer2                | 2026-11-20  | location2                             | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line2      | order2                | tyreB                   | 3          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule1  | line1                     | N             |
      | schedule2  | line2                     | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2

    # first stop: the shipment is completed at loading, the result comes afterwards
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID | QuantityType | IsCompleteShipments | IsShipToday |
      | schedule1             | D            | false               | true        |
    And after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | schedule1             | shipment1  |
    And the shipment identified by shipment1 is completed
    When CT: the result of the stop of shipment schedule schedule1 is posted:
      | EventType      | EventTime                 | ResultCode | OPT.ResultText         | OPT.ResultSignee | OPT.NamesPdf |
      | order_finished | 2026-11-23T16:10:00+01:00 | 29999      | Vor der Tür abgestellt | M. Muster        | Y            |
    And CT: the proof of delivery PDF of the stop of shipment schedule schedule1 is posted with the content "%PDF-1.4 stop one"
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planning1              | D         |
    And CT: the attachments of the shipment shipment1 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains    |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-1.4 stop one      |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Vor der Tür abgestellt |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains    |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-1.4 stop one      |
      | Zustellhinweis-{stop:schedule1}.txt | note     | M. Muster              |

    # second stop: the result and the PDF come before the shipment
    When CT: the result of the stop of shipment schedule schedule2 is posted:
      | EventType      | EventTime                 | ResultCode | OPT.ResultText     | OPT.NamesPdf |
      | order_finished | 2026-11-23T16:40:00+01:00 | 29999      | Beim Nachbarn      | Y            |
    And CT: the proof of delivery PDF of the stop of shipment schedule schedule2 is posted with the content "%PDF-1.4 stop two"
    Then CT: the attachments of the delivery planning planning2 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains |
      | Z_{stop:schedule2}.pdf              | pod      | %PDF-1.4 stop two   |
      | Zustellhinweis-{stop:schedule2}.txt | note     | Beim Nachbarn       |

    When 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID | QuantityType | IsCompleteShipments | IsShipToday |
      | schedule2             | D            | false               | true        |
    And after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | schedule2             | shipment2  |
    And the shipment identified by shipment2 is completed
    Then CT: the attachments of the shipment shipment2 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains |
      | Z_{stop:schedule2}.pdf              | pod      | %PDF-1.4 stop two   |
      | Zustellhinweis-{stop:schedule2}.txt | note     | Beim Nachbarn       |
    And CT: the attachments of the shipment shipment1 are exactly, in any order:
      | FileName                            | Document |
      | Z_{stop:schedule1}.pdf              | pod      |
      | Zustellhinweis-{stop:schedule1}.txt | note     |

  @Id:S34380_TC46
  Scenario: A green result with its PDF: the stop is delivered with its result code, and the PDF and the delivery note are on both plannings of its two orders
  _Given two orders for one address, both sent with the final send as one stop
  _When the result file of the stop (code 202, signee, two packages) is posted, and the PDF named by it afterwards
  _Then nothing is applied before the PDF, and after it both plannings are delivered with the code and carry the PDF and the delivery note
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line2      | order2                | tyreB                   | 3          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule1  | line1                     | N             |
      | schedule2  | line2                     | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK

    # the file of the carrier: one stop with two packages, code 202 (delivered, signed), the PDF named in the file comes as its own file
    When CT: the feedback file "1797537818022_order_finished_driver.one_example.com_Z_20261217-N-1000104-D-0-12345.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261217-N-1000104-D-0-12345 | schedule1        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_ResultCode | IsCT_FinalSent |
      | planning1              | 0             | Y              |
      | planning2              | 0             | Y              |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName | Document |

    When CT: the proof of delivery file "Z_20261217-N-1000104-D-0-12345.pdf" is posted for the stop of shipment schedule schedule1
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | IsCT_FinalSent |
      | planning1              | D         | 202           | Y              |
      | planning2              | D         | 202           | Y              |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains                            |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-                                          |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Lieferung für das Büro, Unterschrift vorhanden |
    And CT: the attachments of the delivery planning planning2 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-               |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Mustermann          |
    And CT: 0 notifications contain "for stop"

  @Id:S34380_TC47
  Scenario: A green result whose PDF does not come is applied after the wait time, without the PDF
  _Given an order finally sent
  _When the result file names a PDF that never arrives, and the pending results are applied before and after the wait of 30 minutes
  _Then the stop is not delivered before the wait is over; after it the stop is delivered with its code and the delivery note, and has no PDF
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule1  | line1                     | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK

    When CT: the feedback file "1796152215069_order_finished_driver.one_example.com_Z_20261201-N-1000101-D-0-12345.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
    And CT: the pending results are applied at 2026-11-23T15:09
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_ResultCode |
      | planning1              | 0             |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName | Document |

    When CT: the pending results are applied at 2026-11-23T15:11
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | IsCT_FinalSent |
      | planning1              | D         | 29999         | Y              |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains              |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Ware am Nebeneingang abgestellt. |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains             |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Beleg liegt bei, Betrag 12,50 € |

  @Id:S34380_TC48
  Scenario: A red result: the order is reported not delivered with the code and the reason, its lock is released, and the next run sends it again
  _Given an order finally sent and locked, the users of the dispatcher role are notified of problems
  _When the result file of the carrier reports the stop cancelled (code 1210, "customer not met")
  _Then the planning is open again and keeps the code, the reason is its delivery note, the lock is released, the dispatcher is told once, and the next day's run has the order
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule1  | line1                     | N             |
    Given CT: the users of the role "WebUI" are notified of problems
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsCT_Locked |
      | schedule1             | Y           |

    When CT: the feedback file "1796160947958_order_cancelled_driver.three_example.com_Z_20261201-T-1000103-D-0-12345.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-T-1000103-D-0-12345 | schedule1        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | CT_StopKey | IsCT_FinalSent |
      | planning1              | O         | 1210          | null       | N              |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsCT_Locked |
      | schedule1             | N           |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | OPT.ContentContains     |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Kunde nicht angetroffen |
    And CT: the user with login "metasfresh" has 1 notice of the message "de.metas.connecttransport.OrdersNotDelivered" containing "{order:order1}: 1210 Abbruch (roter Stopp): Geopunkt falsch"

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 1            |
      | nextT      | T           | N          | 0            |
    And CT: the outbound JSON of send "nextN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID |
      | 20261124-N-location-D-0-55500 | 48.00    | 4     | order1     |

  @Id:S34380_TC50
  Scenario: A file with a key of the old ERP changes nothing and is no notice
  _Given an order finally sent
  _When the file of the carrier for an order of the old ERP (a key not of our format) is posted
  _Then the planning, its result and its attachments are as before, and no notice or issue names the key
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule1  | line1                     | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                    | CT_ResultCode | IsCT_FinalSent |
      | planning1              | 20261123-N-location-D-0-55500 | 0             | Y              |

    When CT: the feedback file "1796200000000_order_finished_driver.one_example.com_Z_351-70001-7700001.csv" is posted as it is
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                    | CT_ResultCode | IsCT_FinalSent |
      | planning1              | 20261123-N-location-D-0-55500 | 0             | Y              |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsCT_Locked |
      | schedule1             | Y           |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName | Document |
    And CT: 0 notifications contain "351-70001-7700001"
    And CT: 0 notifications contain "for stop"
