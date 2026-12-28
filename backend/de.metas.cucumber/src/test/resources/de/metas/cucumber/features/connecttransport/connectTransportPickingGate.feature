@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport picking gate - picking waits for the tour assignment of Connect-Transport
  ## A Connect-Transport order is offered for picking (job list of mobile picking) and a picking job can start only when Connect-Transport's tour assignment
  ## (tour_assigned) for its stop was received after the run's final send, or when the back office released the order for picking by hand.
  ## A stop Connect-Transport reported delivered is not offered again. Orders of other shippers are not affected.
  ## The manual release is tested by e2e/mobile-webui/tests/spec/picking/connectTransportPickingGate.spec.js.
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

  @Id:S34380_TC71
  Scenario: Picking waits for the tour assignment: not offered and no job start after the final send; offered and started after tour_assigned; other shippers not affected
  _Given an order of the Connect-Transport shipper and an order of another shipper, the first sent with the final send
  _When the picker looks at the job list before and after Connect-Transport's tour assignment
  _Then the Connect-Transport order is offered and its job starts only after the assignment; the other order is offered all along
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | C_BPartner_Location_ID | M_Warehouse_ID |
      | order1     | true    | customer      | 2026-11-20  | location               | depot          |
      | order2     | true    | customer2     | 2026-11-20  | location2              | depot          |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1     | tyreA        | 4          | 2026-11-23   | depot                         | ctShipper                   |
      | line2      | order2     | tyreB        | 3          | 2026-11-23   | depot                         | otherShipper                |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute |
      | schedule1  | line1          | N             |
      | schedule2  | line2          | N             |
    Then CT: mobile picking does not offer the sales order order1
    And CT: mobile picking offers the sales order order2

    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then CT: mobile picking does not offer the sales order order1
    And CT: starting a picking job for the sales order order1 is refused with de.metas.connecttransport.OrderNotReleasedForPicking

    # the dispatcher planned the run 20 minutes after the final send
    Given metasfresh has date and time 2026-11-23T15:00:00+01:00[Europe/Berlin]
    When CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
    Then CT: mobile picking offers the sales order order1
    And CT: mobile picking offers the sales order order2
    And start picking job for sales order identified by order1


  # ##########################################################################################################################

  @Id:S34380_TC72
  Scenario: A tour assignment received before the final send does not release the order for picking
  _Given an order sent with an hourly send and assigned to a tour by the dispatcher before the final send
  _When the final send follows
  _Then the order is not offered for picking: the assignment is older than the final send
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
    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | hourlyN    | N           | N          | P             | 1            |
      | hourlyT    | T           | N          | P             | 0            |
    When the CT upload of send "hourlyN" is reported OK
    And CT: the feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is posted for its stops:
      | FileStop                     | ShipmentSchedule |
      | 20261201-N-1000101-D-0-12345 | schedule1        |
    Then CT: mobile picking does not offer the sales order order1

    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | TourRef              | CT_AssignedReceivedAt | IsCT_FinalSent |
      | planning1              | P         | 2026_12_01_Nachttour | 2026-11-23T07:35      | Y              |
    And CT: mobile picking does not offer the sales order order1


  # ##########################################################################################################################

  @Id:S34380_TC73
  Scenario: A stop Connect-Transport reported delivered is not offered for picking again
  _Given an order finally sent and assigned to a tour after the final send, so it is offered for picking
  _When Connect-Transport reports its stop delivered
  _Then the order is not offered for picking any more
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
    Then CT: mobile picking offers the sales order order1

    When CT: the result of the stop of shipment schedule schedule1 is posted:
      | EventType      | EventTime                 | ResultCode | ResultText |
      | order_finished | 2026-12-01T18:00:00+01:00 | 202        | Zugestellt |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planning1              | D         |
    And CT: mobile picking does not offer the sales order order1
