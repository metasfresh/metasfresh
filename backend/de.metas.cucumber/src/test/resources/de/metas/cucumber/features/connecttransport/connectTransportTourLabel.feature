@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport tour labels - one label per piece, printed at the later of picking start and tour assignment
  ## The labels of a Connect-Transport stop (one per piece, 100 x 50 mm) print by themselves when a picking job for one of its orders has started and
  ## Connect-Transport's tour assignment (tour_assigned) for the stop has arrived, whichever comes later; each label once, archived for its label record
  ## and queued for the label printer. The picking job is started through the mobile UI's REST endpoint (the mobile UI itself is unchanged).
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
    And after not more than 60s, there are added M_HUs for inventory
      | M_InventoryLine_ID | M_HU_ID |
      | stock_tyreA        | huTyreA |

    And metasfresh contains ExternalSystem_Config with ScriptedExportConversion
      | ExternalSystem_Config_ID | ExternalSystem_Config_ScriptedExportConversion_ID | AD_Process_OutboundData_ID.Value | TableName |
      | ctConfig                 | ctScriptedConfig                                  | CT_Send_OutboundJSON             | CT_Send   |
    And the CT scripted-export config "ctScriptedConfig" is used
    # the labels go to the label printer through the standard printing: a printer routing and the printing user's printer config
    And metasfresh contains AD_Printer:
      | Identifier   |
      | labelPrinter |
    And metasfresh contains AD_PrinterRouting:
      | Identifier   | AD_Printer_ID |
      | labelRouting | labelPrinter  |
    And the logged-in user has an AD_Printer_Config


  # ##########################################################################################################################

  @Id:S34380_TC80
  Scenario: Picked before the tour assignment: no labels yet; the labels of all pieces print when tour_assigned arrives
  _Given an order finally sent and released for picking by hand, so the picker starts its job and picks all 4 pieces before Connect-Transport assigned the tour
  _When Connect-Transport's tour assignment arrives after the job start
  _Then the order's 4 pieces get 4 labels, each printed once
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
    And CT: the sales order order1 is released for picking without Connect-Transport
    And start picking job for sales order identified by order1
    # the 4 pieces are picked before the assignment: the schedule's quantity to deliver drops to 0, the labels count the quantity sent
    And metasfresh contains M_PickingSlot:
      | Identifier | PickingSlot | IsDynamic |
      | ctSlot     | CT-TL-1     | Y         |
    And scan picking slot identified by ctSlot
    And pick lines
      | PickingLine.byProduct | PickFromHU | QtyPicked |
      | tyreA                 | huTyreA    | 4         |
    # the recompute after the pick: nothing is left to deliver, the 4 pieces are on the pick list
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID.Identifier | QtyToDeliver | QtyPickList |
      | schedule1                        | 0            | 4           |
    Then after not more than 60s, CT: no tour label print is pending
    And CT: the sales order order1 has no printed tour labels

    Given metasfresh has date and time 2026-11-23T15:00:00+01:00[Europe/Berlin]
    When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
    Then after not more than 60s, CT: no tour label print is pending
    And after not more than 60s, CT: the sales order order1 has 4 tour labels, each printed 1 time


  # ##########################################################################################################################

  @Id:S34380_TC81
  Scenario: Tour assignment before the picking start: no labels yet; the labels print when the picking job starts, once
  _Given an order finally sent and assigned to a tour by Connect-Transport after the final send
  _When the picker starts the order's picking job
  _Then the order's 4 pieces get 4 labels, each printed once; a later repeat of the tour assignment prints no label again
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
    Given metasfresh has date and time 2026-11-23T15:00:00+01:00[Europe/Berlin]
    When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
    Then after not more than 60s, CT: no tour label print is pending
    And CT: the sales order order1 has no printed tour labels

    When start picking job for sales order identified by order1
    Then after not more than 60s, CT: the sales order order1 has 4 tour labels, each printed 1 time

    When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
    Then after not more than 60s, CT: no tour label print is pending
    And after not more than 60s, CT: the sales order order1 has 4 tour labels, each printed 1 time
