@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport feedback - the results and the planned tours of the stops
  ## The result of a delivered stop (text, signee, proof-of-delivery PDF) is posted through the feedback endpoints the poller uses. The proof of delivery and the
  ## delivery note are attached to the stop's delivery plannings and to its shipment(s); a stop whose shipment does not exist yet gets them when the shipment is completed.
  ## The planned tour (tour_assigned) and a cancelled tour (tour_cancelled) of the dispatcher are posted as the carrier's files, converted by the poller's import script.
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
      | Identifier | IsCustomer | M_PricingSystem_ID |
      | customer   | Y          | ps                 |
      | customer2  | Y          | ps                 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier | C_BPartner_ID | IsBillToDefault | IsShipToDefault | Address1        | Postal | City        |
      | location   | customer      | true            | true            | Musterstrasse 5 | 12345  | Musterstadt |
      | location2  | customer2     | true            | true            | Beispielweg 7   | 12346  | Musterstadt |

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
      | Identifier         | M_Tour_ID         | ValidFrom  | IsWeekly | OnMonday | OnTuesday | OnWednesday | OnThursday | OnFriday | OnSaturday | OnSunday |
      | customerNightTourV | customerNightTour | 2000-01-01 | Y        | Y        | Y         | Y           | Y          | Y        | Y          | Y        |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | location               | N             | 10    |
      | customerNightTourV | location2              | N             | 20    |
    And metasfresh contains M_Inventories:
      | Identifier | M_Warehouse_ID | MovementDate |
      | stock      | depot          | 2026-11-20   |
    And metasfresh contains M_InventoriesLines:
      | Identifier  | M_Inventory_ID | M_Product_ID | UOM.X12DE355 | QtyCount | QtyBook |
      | stock_tyreA | stock          | tyreA        | PCE          | 1000     | 0       |
      | stock_tyreB | stock          | tyreB        | PCE          | 1000     | 0       |
    And the inventory identified by stock is completed

    And metasfresh contains ExternalSystem_Config with ScriptedExportConversion
      | ExternalSystem_Config_ID | ExternalSystem_Config_ScriptedExportConversion_ID | AD_Process_OutboundData_ID.Value | TableName |
      | ctConfig                 | ctScriptedConfig                                  | CT_Send_OutboundJSON             | CT_Send   |
    And the CT scripted-export config "ctScriptedConfig" is used


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC52
  Scenario: The proof of delivery and the delivery note of a stop are on its shipment, also when the shipment is completed after the result
  _Given two orders for two addresses of the Nachttour, both sent with the final send
  _When the shipment of the first stop is completed (loading) and then its result with a text, a signee and a PDF is posted
  _Then the shipment and the planning of the first stop carry the PDF and the delivery note
  _When the result and the PDF of the second stop are posted before its shipment exists, and the shipment is completed afterwards
  _Then the entries stay on the planning until the completion, and then the shipment carries them too
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
      | order2     | true    | customer2     | 2026-11-20  | location2              | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
      | line2      | order2     | tyreB        | 3          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
      | schedule2  | line2          | N             |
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
      | EventType      | EventTime                 | ResultCode | ResultText             | ResultSignee | NamesPdf |
      | order_finished | 2026-11-23T16:10:00+01:00 | 29999      | Vor der Tür abgestellt | M. Muster    | Y        |
    And CT: the proof of delivery PDF of the stop of shipment schedule schedule1 is posted with the content "%PDF-1.4 stop one"
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planning1              | D         |
    And CT: the attachments of the shipment shipment1 are exactly, in any order:
      | FileName                            | Document | ContentContains        |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-1.4 stop one      |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Vor der Tür abgestellt |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | ContentContains   |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-1.4 stop one |
      | Zustellhinweis-{stop:schedule1}.txt | note     | M. Muster         |

    # second stop: the result and the PDF come before the shipment
    When CT: the result of the stop of shipment schedule schedule2 is posted:
      | EventType      | EventTime                 | ResultCode | ResultText    | NamesPdf |
      | order_finished | 2026-11-23T16:40:00+01:00 | 29999      | Beim Nachbarn | Y        |
    And CT: the proof of delivery PDF of the stop of shipment schedule schedule2 is posted with the content "%PDF-1.4 stop two"
    Then CT: the attachments of the delivery planning planning2 are exactly, in any order:
      | FileName                            | Document | ContentContains   |
      | Z_{stop:schedule2}.pdf              | pod      | %PDF-1.4 stop two |
      | Zustellhinweis-{stop:schedule2}.txt | note     | Beim Nachbarn     |

    When 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID | QuantityType | IsCompleteShipments | IsShipToday |
      | schedule2             | D            | false               | true        |
    And after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | schedule2             | shipment2  |
    And the shipment identified by shipment2 is completed
    Then CT: the attachments of the shipment shipment2 are exactly, in any order:
      | FileName                            | Document | ContentContains   |
      | Z_{stop:schedule2}.pdf              | pod      | %PDF-1.4 stop two |
      | Zustellhinweis-{stop:schedule2}.txt | note     | Beim Nachbarn     |
    And CT: the attachments of the shipment shipment1 are exactly, in any order:
      | FileName                            | Document |
      | Z_{stop:schedule1}.pdf              | pod      |
      | Zustellhinweis-{stop:schedule1}.txt | note     |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC46
  Scenario: A green result with its PDF: the stop is delivered with its result code, and the PDF and the delivery note are on both plannings of its two orders
  _Given two orders for one address, both sent with the final send as one stop
  _When the result file of the stop (code 202, signee, two packages) is posted, and the PDF named by it afterwards
  _Then nothing is applied before the PDF, and after it both plannings are delivered with the code and carry the PDF and the delivery note
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
      | order2     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
      | line2      | order2     | tyreB        | 3          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
      | schedule2  | line2          | N             |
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
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | CT_ResultAt             | IsCT_FinalSent |
      | planning1              | D         | 202           | 2026-12-17T21:03:38.022 | Y              |
      | planning2              | D         | 202           | 2026-12-17T21:03:38.022 | Y              |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | ContentContains                                |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-                                          |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Lieferung für das Büro, Unterschrift vorhanden |
    And CT: the attachments of the delivery planning planning2 are exactly, in any order:
      | FileName                            | Document | ContentContains |
      | Z_{stop:schedule1}.pdf              | pod      | %PDF-           |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Mustermann      |
    And CT: 0 notifications contain "for stop"


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC47
  Scenario: A green result whose PDF does not come is applied after the wait time, without the PDF
  _Given an order finally sent
  _When the result file names a PDF that never arrives, and the pending results are applied before and after the wait of 30 minutes
  _Then the stop is not delivered before the wait is over; after it the stop is delivered with its code and the delivery note, and has no PDF
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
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
      | FileName                            | Document | ContentContains                  |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Ware am Nebeneingang abgestellt. |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | ContentContains                 |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Beleg liegt bei, Betrag 12,50 € |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC48
  Scenario: A red result: the order is reported not delivered with the code and the reason, its lock is released, and the next run sends it again
  _Given an order finally sent and locked, the users of the dispatcher role are notified of problems
  _When the result file of the carrier reports the stop cancelled (code 1210, "customer not met")
  _Then the planning is open again and keeps the code, the reason is its delivery note, the lock is released, the dispatcher is told once, and the next day's run has the order
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
    Given CT: the users of the role "WebUI" are notified of problems
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule1             | Y                    |

    When CT: the feedback file "1796160947958_order_cancelled_driver.three_example.com_Z_20261201-T-1000103-D-0-12345.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-T-1000103-D-0-12345 | schedule1        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | CT_ResultAt             | CT_StopKey | IsCT_FinalSent |
      | planning1              | O         | 1210          | 2026-12-01T22:35:47.958 | null       | N              |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule1             | N                    |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | ContentContains         |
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


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC50
  Scenario: A file with a key of the old ERP changes nothing and is no notice
  _Given an order finally sent
  _When the file of the carrier for an order of the old ERP (a key not of our format) is posted
  _Then the planning, its result and its attachments are as before, and no notice or issue names the key
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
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
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule1             | Y                    |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName | Document |
    And CT: 0 notifications contain "351-70001-7700001"
    And CT: 0 notifications contain "for stop"


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC44
  Scenario: The planned tour of the dispatcher: the stops get their tour, position, driver and ETAs
  _Given two orders for two addresses, both sent with the final send
  _When the tour_assigned file of the carrier is posted
  _Then a Connect-Transport tour with the tour reference and the driver exists in the run, and both stops are planned on it with the position NR and their ETAs
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
      | order2     | true    | customer2     | 2026-11-20  | location2              | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
      | line2      | order2     | tyreB        | 3          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
      | schedule2  | line2          | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | TourRef | CT_StopSeqNo |
      | planning1              | null    | 0            |
      | planning2              | null    | 0            |

    # the dispatcher planned the run: the file has the depot stops, the pickups and the deliveries of both orders; the delivery of order2 is the 4th stop, the one of order1 the 5th
    When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
      | 20261201-N-1000102-D-0-12345 | schedule2        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: the Connect-Transport tours of the run of send "finalN" are, in any order:
      | TourRef              | DriverName | DriverEMail            | IsActive | IsFinished | TourStart |
      | 2026_12_01_Nachttour | driver.one | driver.one@example.com | Y        | N          | null      |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | TourRef              | CT_StopSeqNo | CT_ETA_Arrived   | CT_ETA_Done      | CT_AssignedReceivedAt | IsCT_FinalSent |
      | planning1              | P         | 2026_12_01_Nachttour | 5            | 2026-11-23T17:28 | 2026-11-23T17:33 | 2026-11-23T14:40      | Y              |
      | planning2              | P         | 2026_12_01_Nachttour | 4            | 2026-11-23T17:13 | 2026-11-23T17:18 | 2026-11-23T14:40      | Y              |
    And CT: 0 notifications contain "for stop"


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC45
  Scenario: A newer tour_assigned moves a stop to another tour; the older file replayed afterwards changes nothing
  _Given two orders for two addresses planned on one tour by the first tour_assigned file
  _When a newer file moves the stop of order1 to another tour at position 1, and then the first file is posted again
  _Then the stop of order1 is on the other tour, the stop of order2 and both tours stay as they are, and the replay changes nothing
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
      | order2     | true    | customer2     | 2026-11-20  | location2              | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
      | line2      | order2     | tyreB        | 3          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
      | schedule2  | line2          | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
      | 20261201-N-1000102-D-0-12345 | schedule2        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | TourRef              | CT_StopSeqNo |
      | planning1              | P         | 2026_12_01_Nachttour | 5            |
      | planning2              | P         | 2026_12_01_Nachttour | 4            |

    # a later file of the carrier: the dispatcher moved the stop of order1 to a second tour as its first stop
    When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule | TourRef                | StopPosition | EventTime                 |
      | 20261201-N-1000101-D-0-12345 | schedule1        | 2026_12_01_Nachttour_2 | 1            | 2026-12-01T16:00:00+01:00 |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | TourRef                | CT_StopSeqNo |
      | planning1              | P         | 2026_12_01_Nachttour_2 | 1            |
      | planning2              | P         | 2026_12_01_Nachttour   | 4            |
    And CT: the Connect-Transport tours of the run of send "finalN" are, in any order:
      | TourRef                | DriverName | IsActive |
      | 2026_12_01_Nachttour   | driver.one | Y        |
      | 2026_12_01_Nachttour_2 | driver.one | Y        |

    # the first file arrives again (a re-delivered file): it is older than what the stop of order1 carries, and the stop of order2 carries it already
    When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
      | 20261201-N-1000102-D-0-12345 | schedule2        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | TourRef                | CT_StopSeqNo |
      | planning1              | P         | 2026_12_01_Nachttour_2 | 1            |
      | planning2              | P         | 2026_12_01_Nachttour   | 4            |
    And CT: the Connect-Transport tours of the run of send "finalN" are, in any order:
      | TourRef                | DriverName | IsActive |
      | 2026_12_01_Nachttour   | driver.one | Y        |
      | 2026_12_01_Nachttour_2 | driver.one | Y        |
    And CT: 0 notifications contain "for stop"


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC49
  Scenario: A cancelled tour: the open stop is reported not delivered and planned again, the stop delivered before stays delivered
  _Given two orders for two addresses on a planned tour, the stop of order1 delivered
  _When the tour_cancelled file of the carrier is posted
  _Then order1 stays delivered and on its tour, order2 is open again without tour, with the tour code, and unlocked; the dispatcher is told about order2 only, and the next day's run has order2 only
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
      | order2     | true    | customer2     | 2026-11-20  | location2              | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
      | line2      | order2     | tyreB        | 3          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
      | schedule2  | line2          | N             |
    And CT: the users of the role "WebUI" are notified of problems
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
      | 20261201-N-1000102-D-0-12345 | schedule2        |
    # the driver delivered the stop of order1 (a green stop, no PDF named) before the tour was cancelled
    And CT: the result of the stop of shipment schedule schedule1 is posted:
      | EventType      | EventTime                 | ResultCode | ResultText             |
      | order_finished | 2026-12-01T17:00:00+01:00 | 29999      | Vor der Tür abgestellt |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | TourRef              |
      | planning1              | D         | 29999         | 2026_12_01_Nachttour |

    # the file of the cancelled tour has the stops of both orders, and one more order the scenario has not
    When CT: the feedback file "1796143453134_tour_cancelled_driver.two_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000105-D-0-12345 | schedule1        |
      | 20261201-N-1000106-D-0-12345 | schedule2        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: the current planning of shipment schedule schedule2 is loaded as planning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | TourRef              | IsCT_FinalSent |
      | planning1              | D         | 29999         | 2026_12_01_Nachttour | Y              |
      | planning2              | O         | 1098          | null                 | N              |
    # the file has no driver text for this stop: its delivery note states the reason "tour cancelled"
    And CT: the attachments of the delivery planning planning2 are exactly, in any order:
      | FileName                            | Document | ContentContains  |
      | Zustellhinweis-{stop:schedule2}.txt | note     | Tour abgebrochen |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule1             | Y                    |
      | schedule2             | N                    |
    And CT: the Connect-Transport tours of the run of send "finalN" are, in any order:
      | TourRef              | DriverName | IsActive |
      | 2026_12_01_Nachttour | driver.one | Y        |
    And CT: the user with login "metasfresh" has 1 notice of the message "de.metas.connecttransport.OrdersNotDelivered" containing "{order:order2}: 1098"
    And CT: the user with login "metasfresh" has 0 notices of the message "de.metas.connecttransport.OrdersNotDelivered" containing "{order:order1}"

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 1            |
      | nextT      | T           | N          | 0            |
    And CT: the outbound JSON of send "nextN" has stops:
      | stopKey                        | weightKg | space | C_Order_ID |
      | 20261124-N-location2-D-0-55500 | 36.63    | 3     | order2     |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC59
  Scenario: The reason of a cancelled tour that stands on the delivery row only is in the delivery note
  _Given an order finally sent
  _When the tour_cancelled file is posted, whose pickup row of the stop has no text and whose delivery row has one
  _Then the stop is planned again and its delivery note states that text
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK

    When CT: the feedback file "1796143453134_tour_cancelled_driver.two_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-T-1000107-D-0-12345 | schedule1        |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | IsCT_FinalSent |
      | planning1              | O         | 1098          | N              |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName                            | Document | ContentContains      |
      | Zustellhinweis-{stop:schedule1}.txt | note     | Zustellung entfallen |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC60
  Scenario: The finished tour of the carrier: the Connect-Transport tour of its stops is marked finished
  _Given two orders for two addresses planned on one tour
  _When the tour_finished file of the carrier is posted
  _Then the tour of the run is finished and has the start of the file
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
      | order2     | true    | customer2     | 2026-11-20  | location2              | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
      | line2      | order2     | tyreB        | 3          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
      | schedule2  | line2          | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
      | 20261201-N-1000102-D-0-12345 | schedule2        |
    Then CT: the Connect-Transport tours of the run of send "finalN" are, in any order:
      | TourRef              | DriverName | IsFinished | TourStart |
      | 2026_12_01_Nachttour | driver.one | N          | null      |

    When CT: the feedback file "1796153130889_tour_finished_driver.one_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
      | 20261201-N-1000102-D-0-12345 | schedule2        |
    Then CT: the Connect-Transport tours of the run of send "finalN" are, in any order:
      | TourRef              | DriverName | IsFinished | TourStart           |
      | 2026_12_01_Nachttour | driver.one | Y          | 2026-12-01T18:33:03 |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC65
  Scenario: A finished return pickup: the customer-side result makes the pickup picked up with its code, its confirmation PDF is attached to it
  _Given an order and a return pickup at the same address, both sent with the final send
  _When the result file of the carrier reports the pickup stop finished (A row: picked up at the customer, Z row: handed in at the depot), and the confirmation PDF of the customer side follows
  _Then the pickup is picked up (P) with the code of the customer-side row, and carries the PDF as proof
  # the result file and the PDF are built from the spec 1.9 text; there is no real pickup sample yet
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup1    | customer      | location               | tyreA        | 2   |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                    | IsCT_FinalSent |
      | pickup1           | S                  | 20261123-N-location-P-0-55500 | Y              |

    When CT: the feedback file "pickup_order_finished_A_Z.csv" is posted for its pickup stops:
      | FileStop                     | ReturnPickups |
      | 20261201-N-1000108-P-0-12345 | pickup1       |
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_ResultCode | CT_StopKey                    |
      | pickup1           | P                  | 100           | 20261123-N-location-P-0-55500 |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_ResultCode | IsCT_FinalSent |
      | planning1              | 0             | Y              |

    When CT: the confirmation file "A_20261201-N-1000108-P-0-12345.pdf" is posted for the stop of return pickup pickup1
    Then CT: the attachments of the return pickup pickup1 are exactly, in any order:
      | FileName                   | Document | ContentContains |
      | A_{pickupStop:pickup1}.pdf | pod      | %PDF-           |
    And CT: the attachments of the delivery planning planning1 are exactly, in any order:
      | FileName | Document |
    And CT: 0 notifications contain "for stop"


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC66
  Scenario: A cancelled return pickup: the pickup is open again with the code, the dispatcher is told once, the re-upload of the run leaves it out, the next run's delivery to the address takes it
  _Given an order and a return pickup at the same address, both sent with the final send, the users of the dispatcher role are notified of problems
  _When the result file of the carrier reports the pickup stop cancelled (code 1110 on the A row, 1210 on the Z row), then the run is re-uploaded, then an order for the next day arrives
  _Then the pickup is open (O) with the code and the run it left, one notice names it, the re-upload has the delivery only, and the next day's file has the new delivery and the pickup
  # the result file is built from the spec 1.9 text; there is no real pickup sample yet
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup1    | customer      | location               | tyreA        | 2   |
    Given CT: the users of the role "WebUI" are notified of problems
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK

    When CT: the feedback file "pickup_order_cancelled_A_Z.csv" is posted for its pickup stops:
      | FileStop                     | ReturnPickups |
      | 20261201-N-1000108-P-0-12345 | pickup1       |
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_ResultCode | CT_StopKey | CT_RunDate | IsCT_FinalSent | CT_ReEntryFromRunDate |
      | pickup1           | O                  | 1110          | null       | null       | N              | 2026-11-23            |
    And CT: the user with login "metasfresh" has 1 notice of the message "de.metas.connecttransport.OrdersNotDelivered" containing "{pickup:pickup1}: 1110"
    And CT: 0 notifications contain "for stop"

    # the re-upload of the run leaves it out (re-entry guard), the delivery goes again
    When metasfresh has date and time 2026-11-23T15:20:00+01:00[Europe/Berlin]
    And CT: "Connect-Transport re-upload" is run for the tour instance of send finalN
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | reUploadN  | N           | Y          | P             | 1            |
    And CT: the upload file of send "reUploadN" has stops:
      | stopKey                       | direction | C_Order_ID |
      | 20261123-N-location-D-0-55500 | D         | order1     |

    # the next day's run with a delivery to the address takes it
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order2     | true    | customer      | 2026-11-23  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line2      | order2     | tyreB        | 2          | 2026-11-24   | depot                         | ctShipper                   |
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule2  | line2          | N             |
    When the CT upload of send "reUploadN" is reported OK
    And CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 2            |
      | nextT      | T           | N          | 0            |
    And CT: the upload file of send "nextN" has stops:
      | stopKey                       | direction | M_ReturnPickup_ID | C_Order_ID |
      | 20261124-N-location-D-0-55500 | D         | null              | order2     |
      | 20261124-N-location-P-0-55500 | P         | pickup1           |            |
    And CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                    | CT_ReEntryFromRunDate |
      | pickup1           | S                  | 20261124-N-location-P-0-55500 | null                  |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC67
  Scenario: Goods received for a picked-up return pickup: a completed customer return in the quality-return warehouse, the pickup is received with it
  _Given an order and a return pickup at the same address, sent with the final send, and the carrier reported the pickup finished
  _When the goods of the pickup are received at the warehouse
  _Then a completed customer return of the pickup's product and quantity is in the quality-return warehouse, and the pickup is received (R) with it
  # the result file is built from the spec 1.9 text; there is no real pickup sample yet
    Given metasfresh contains M_Warehouse:
      | M_Warehouse_ID  | IsQualityReturnWarehouse |
      | returnWarehouse | Y                        |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup1    | customer      | location               | tyreA        | 2   |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the feedback file "pickup_order_finished_A_Z.csv" is posted for its pickup stops:
      | FileStop                     | ReturnPickups |
      | 20261201-N-1000108-P-0-12345 | pickup1       |
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus |
      | pickup1           | P                  |

    When CT: the goods of the return pickup pickup1 are received
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus |
      | pickup1           | R                  |
    And CT: the customer return of the return pickup pickup1 is completed in warehouse returnWarehouse
