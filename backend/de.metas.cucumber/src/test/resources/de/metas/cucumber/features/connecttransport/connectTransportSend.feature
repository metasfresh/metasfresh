@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport send side - from open sales orders to the final send and the order lock
  ## Tyre sales orders of a Connect-Transport shipper are grouped into stops (one per customer address, run date, tour type and depot) and sent
  ## to Connect-Transport hourly (Nachttour N and Tagtour T), with the quantity available for delivery at the depot; the runs of one time slot go
  ## out in one upload file. The final send at the cut-off locks the orders. The upload result is simulated
  ## by the real /externalstatus/{AD_PInstance_ID}/ok and /error callbacks; the clock is set by the scheduler step (org time zone).
  ## Run day in all scenarios: Monday 2026-11-23, send start 06:30, cut-off 14:30, final send 14:40, retry every 5 min, deadline 15:30.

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
      | tyreC      | 10.00 KGM   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | plv                    | tyreA        | 80.00    | PCE               | Normal                        |
      | plv                    | tyreB        | 90.00    | PCE               | Normal                        |
      | plv                    | tyreC        | 70.00    | PCE               | Normal                        |

    And metasfresh contains C_BPartners without locations:
      | Identifier  | IsCustomer | M_PricingSystem_ID |
      | customer    | Y          | ps                 |
      | dayCustomer | Y          | ps                 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier  | C_BPartner_ID.Identifier | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1        | Postal | City        |
      | location    | customer                 | true                | true                | Musterstrasse 5 | 12345  | Musterstadt |
      | dayLocation | dayCustomer              | true                | true                | Tagweg 3        | 54321  | Tagstadt    |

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
      | customerDayTour   | T        |
    And CT: the run tours are nightTour (Nachttour) and dayTour (Tagtour)
    And metasfresh contains M_TourVersions:
      | Identifier          | M_Tour_ID         | ValidFrom  | IsWeekly | OnMonday | OnTuesday | OnWednesday | OnThursday | OnFriday | OnSaturday | OnSunday |
      | customerNightTourV  | customerNightTour | 2000-01-01 | Y        | Y        | Y         | Y           | Y          | Y        | Y          | Y        |
      | customerDayTourV    | customerDayTour   | 2000-01-01 | Y        | Y        | Y         | Y           | Y          | Y        | Y          | Y        |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | location               | N             | 10    |
      | customerDayTourV   | dayLocation            | N             | 10    |
    # a run sends only what is available for delivery: tyreA and tyreB are in stock at the depot, tyreC is not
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

  @Id:S34380_TC1
  Scenario: Hourly send - one stop per address with weight and space, keyed planning, outbound JSON
  _Given 4 tyre orders of one customer at one location, all for today's Nachttour
  _When the 07:30 slot is due
  _Then one send per tour type is created, the plannings carry the stop key, and the outbound JSON has one stop of 132.84 kg / 11 pieces
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | order3     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | order4     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line2      | order2                | tyreA                   | 3          | 2026-11-23       | depot                         | ctShipper                   |
      | line3      | order3                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
      | line4      | order4                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And the order identified by order3 is completed
    And the order identified by order4 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule1  | line1                     | N             |
      | schedule2  | line2                     | N             |
      | schedule3  | line3                     | N             |
      | schedule4  | line4                     | N             |

    When CT: the scheduler ticks at 2026-11-23T07:35

    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount | IsExportInvoked |
      | hourlyN    | N           | N          | P             | 1            | Y               |
      | hourlyT    | T           | N          | P             | 0            | Y               |
    And CT: the current planning of shipment schedule schedule1 is loaded as planning1
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                    | CT_RunDate | CT_DeliveryDate | CT_TourType | CT_Status | IsCT_FinalSent |
      | planning1              | 20261123-N-location-D-0-55500 | 2026-11-23 | 2026-11-24      | N           | O         | N              |
    And CT: the outbound JSON of send "hourlyN" has stops:
      | stopKey                       | weightKg | space | itemCount | C_Order_ID                  |
      | 20261123-N-location-D-0-55500 | 132.84   | 11    | 4         | order1,order2,order3,order4 |

  @Id:S34380_TC26
  Scenario: Z_EMAIL falls back to the invoice e-mail of the partner (bill-to contact) when the delivery address has no e-mail
  _Given one Nachttour order whose delivery location has neither a tour-notification e-mail nor an e-mail, and a customer with a default bill-to contact
  _When the 07:30 slot is due
  _Then the outbound JSON stop carries the bill-to contact's e-mail as email
    Given metasfresh contains AD_Users:
      | AD_User_ID.Identifier | C_BPartner_ID.Identifier | EMail                    | IsBillToContact_Default | IsInvoiceEmailEnabled |
      | billContact           | customer                 | billing.ct26@example.com | Y                       | Y                     |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line1      | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule1  | line1                     | N             |

    When CT: the scheduler ticks at 2026-11-23T07:35

    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount | IsExportInvoked |
      | hourlyN    | N           | N          | P             | 1            | Y               |
      | hourlyT    | T           | N          | P             | 0            | Y               |
    And CT: the outbound JSON of send "hourlyN" has stops:
      | stopKey                       | email                    |
      | 20261123-N-location-D-0-55500 | billing.ct26@example.com |

  @Id:S34380_TC2
  Scenario: Order voided between two sends is dropped from the next snapshot and its planning is cleared
  _Given 2 orders of one customer at one location, sent hourly at 07:30
  _When one order is voided and the 08:30 slot is due
  _Then the next send has the remaining order only, the voided order's planning lost its stop
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_order2 | order2                | tyreA                   | 3          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
      | schedule_order2 | line_order2               | N             |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | firstN     | N           | N          | P             | 1            |
      | firstT     | T           | N          | P             | 0            |
    And CT: the outbound JSON of send "firstN" has stops:
      | stopKey                       | weightKg | space | itemCount |
      | 20261123-N-location-D-0-55500 | 84.00    | 7     | 2         |
    And CT: the current planning of shipment schedule schedule_order2 is loaded as planning2

    When the order identified by order2 is voided
    And the shipment schedule identified by schedule_order2 is processed after not more than 60 seconds
    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "firstN" is reported OK
    And CT: the scheduler ticks at 2026-11-23T08:35

    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | secondN    | N           | N          | P             | 1            |
      | secondT    | T           | N          | P             | 0            |
    And CT: the outbound JSON of send "secondN" has stops:
      | stopKey                       | weightKg | space | itemCount | C_Order_ID |
      | 20261123-N-location-D-0-55500 | 48.00    | 4     | 1         | order1     |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey | CT_RunDate | CT_Status |
      | planning2              | null       | null       | null      |

  @Id:S34380_TC3
  Scenario: Day to night switch of the order and a delivery address change move the stop and clear the old Connect-Transport status
  _Given a Nachttour order that was sent hourly
  _When the order is switched to Tagtour, and later its delivery address is overridden
  _Then each send moves the stop to the new key; the Connect-Transport status of the old stop is reset to waiting for tour
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And metasfresh contains C_BPartner_Locations:
      | Identifier    | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault |
      | otherLocation | customer                 | 4000000000011 | false               | false               |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | otherLocation          | N             | 20    |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | firstN     | N           | 1            |
      | firstT     | T           | 0            |
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                    | CT_TourType |
      | planning1              | 20261123-N-location-D-0-55500 | N           |

    # day <-> night switch on the order
    When update order
      | C_Order_ID | TourType |
      | order1     | T        |
    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "firstN" is reported OK
    And CT: the scheduler ticks at 2026-11-23T08:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | secondN    | N           | 0            |
      | secondT    | T           | 1            |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                    | CT_TourType | CT_RunDate | CT_DeliveryDate |
      | planning1              | 20261123-T-location-D-0-55500 | T           | 2026-11-23 | 2026-11-24      |

    # delivery address change, with a stale Connect-Transport status on the planning
    When update M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planning1              | P         |
    And update shipment schedules
      | M_ShipmentSchedule_ID | C_BPartner_Override_ID | C_BP_Location_Override_ID |
      | schedule_order1       | customer               | otherLocation             |
    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "secondN" is reported OK
    And CT: the scheduler ticks at 2026-11-23T09:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | thirdN     | N           | 0            |
      | thirdT     | T           | 1            |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                         | CT_Status |
      | planning1              | 20261123-T-otherLocation-D-0-55500 | O         |

  @Id:S34380_TC4
  Scenario: Final send locks the orders only after the upload succeeded; the locked order cannot be reactivated, voided or closed
  _Given an order, When the final send is made and its upload is reported OK
  _Then plannings are final-sent, the schedule is locked and the tour instance carries the final-sent time
  _And reactivating, voiding, closing the order, closing the schedule, re-dating it and closing its invoice candidate are rejected
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent |
      | planning1              | N              |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | N                    |
    When the CT upload of send "finalN" is reported OK
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_StopKey                    |
      | planning1              | Y              | 20261123-N-location-D-0-55500 |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |
    And validate CT_Send:
      | CT_Send_ID | CT_SendStatus |
      | finalN     | S             |
    And CT: CT_FinalSentAt of the tour instance of send finalN is set
    And CT: the order order1 cannot be reactivated because it is CT-locked
    And CT: the order order1 cannot be voided because it is CT-locked
    And CT: the order order1 cannot be closed because it is CT-locked
    And CT: closing shipment schedule schedule_order1 is rejected because it is CT-locked
    When the M_ShipmentSchedule_CloseShipmentSchedules process is run for selection:
      | M_ShipmentSchedule_ID |
      | schedule_order1       |
    Then the M_ShipmentSchedule_CloseShipmentSchedules process is rejected with error code "DELIVERY_DATA_LOCKED"
    And CT: changing the delivery date of shipment schedule schedule_order1 to 2026-11-30 with the process is rejected because it is CT-locked
    And after not more than 120s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier |
      | ic_order1                         | line_order1               |
    And CT: closing invoice candidate ic_order1 with the process is rejected because it is CT-locked
    And after not more than 30s, validate shipment schedules:
      | M_ShipmentSchedule_ID | IsClosed |
      | schedule_order1       | false    |

  @Id:S34380_TC5
  Scenario Outline: Every delivery override of a locked shipment schedule is rejected (<column>)
  _Given an order whose final send succeeded
  _When <column> of its shipment schedule is changed
  _Then the change is rejected with the lock message
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then CT: changing the shipment schedule is rejected because it is CT-locked:
      | M_ShipmentSchedule_ID | <column> |
      | schedule_order1       | <value>  |

    Examples:
      | column                    | value        |
      | QtyOrdered_Override       | 5            |
      | QtyToDeliver_Override     | 3            |
      | DeliveryDate_Override     | 2026-11-30   |
      | PreparationDate_Override  | 2026-11-30   |
      | C_BP_Location_Override_ID | dayLocation  |
      | C_BPartner_Override_ID    | dayCustomer  |
      | M_Warehouse_Override_ID   | depot        |
      | DeliveryRule_Override     | F            |
      | DeliveryViaRule_Override  | P            |
      | M_Shipper_ID              | otherShipper |

  @Id:S34380_TC23
  Scenario: The lock blocks user changes only: completing a partial shipment of a locked order closes its schedule
  _Given an order of 4 tyres whose final send succeeded, and partially shipped schedules are closed on shipment completion
  _When a shipment of 2 tyres is generated and completed
  _Then the shipment is completed and the system closes the schedule although it is locked; the lock stays
    Given temporarily set sys config boolean value true for sys config 'M_ShipmentSchedule_Close_PartiallyShipped'
    And metasfresh contains M_Inventories:
      | Identifier | M_Warehouse_ID | MovementDate |
      | inventory  | depot          | 2026-11-20   |
    And metasfresh contains M_InventoriesLines:
      | Identifier | M_Inventory_ID.Identifier | M_Product_ID.Identifier | UOM.X12DE355 | QtyCount | QtyBook |
      | il_tyreA   | inventory                 | tyreA                   | PCE          | 10       | 0       |
    And the inventory identified by inventory is completed
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |

    When 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID | QuantityType | IsCompleteShipments | IsShipToday | QtyToDeliver_Override_For_M_ShipmentSchedule_ID |
      | schedule_order1       | D            | true                | false       | 2                                               |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | OPT.DocStatus |
      | schedule_order1                  | shipment1             | CO            |
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID | IsClosed |
      | schedule_order1       | true     |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |

  @Id:S34380_TC25
  Scenario: A locked order ships at loading from the delivery planning; a close of a still-open locked schedule stays refused
  _Given an order of two lines (4 and 3 tyres) whose final send succeeded
  _When a shipment of 4 is generated from the delivery planning of the first line
  _Then the shipment completes and its schedule is processed, while closing the second, still open, locked schedule is rejected
    Given metasfresh contains M_Inventories:
      | Identifier | M_Warehouse_ID | MovementDate |
      | inventory  | depot          | 2026-11-20   |
    And metasfresh contains M_InventoriesLines:
      | Identifier | M_Inventory_ID.Identifier | M_Product_ID.Identifier | UOM.X12DE355 | QtyCount | QtyBook |
      | il_tyreA   | inventory                 | tyreA                   | PCE          | 10       | 0       |
      | il_tyreB   | inventory                 | tyreB                   | PCE          | 10       | 0       |
    And the inventory identified by inventory is completed
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_order2 | order1                | tyreB                   | 3          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
      | schedule_order2 | line_order2               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order2       | Y                    |
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1

    When the delivery planning identified by planning1 generates a shipment:
      | DeliveryDate | Qty | OPT.M_InOut_ID |
      | 2026-11-23   | 4   | shipment1      |
    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | OPT.DocStatus |
      | schedule_order1                  | shipment1             | CO            |
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID | QtyDelivered | OPT.Processed |
      | schedule_order1       | 4            | true          |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |

    And CT: closing shipment schedule schedule_order2 is rejected because it is CT-locked
    When the M_ShipmentSchedule_CloseShipmentSchedules process is run for selection:
      | M_ShipmentSchedule_ID |
      | schedule_order2       |
    Then the M_ShipmentSchedule_CloseShipmentSchedules process is rejected with error code "DELIVERY_DATA_LOCKED"
    And after not more than 30s, validate shipment schedules:
      | M_ShipmentSchedule_ID | IsClosed |
      | schedule_order2       | false    |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order2       | Y                    |

  @Id:S34380_TC24
  Scenario: Early "send final now" ends the run's sends: no hourly send after it, the lock covers exactly the final file, a later order goes into the next day's run
  _Given order1 sent in the 10:30 hourly slot, then "send final now" at 11:00 before the cut-off
  _When the hourly slots 11:30 and 12:30 and the cut-off slot pass, and order2 is entered at 11:05
  _Then no Nachttour send follows the early final send, the success locks order1 only, and order2 is in the next day's run only
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T10:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | hourlyN    | N           | N          | P             | 1            |
      | hourlyT    | T           | N          | P             | 0            |

    When metasfresh has date and time 2026-11-23T11:00:00+01:00[Europe/Berlin]
    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "hourlyN" is reported OK
    And CT: "send final now" is run for the tour instance of send hourlyN
    Then CT: the new sends are:
      | Identifier  | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | earlyFinalN | N           | Y          | P             | 1            |
    # order2 is entered while the final file awaits its response: it is not in that file and not locked by its success
    When metasfresh has date and time 2026-11-23T11:05:00+01:00[Europe/Berlin]
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order2     | true    | customer                 | 2026-11-23  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order2 | order2                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order2 | line_order2               | N             |

    # the response of Connect-Transport to the final file arrives within minutes (before the next file goes out)
    When metasfresh has date and time 2026-11-23T11:10:00+01:00[Europe/Berlin]
    And the CT upload of send "earlyFinalN" is reported OK

    # the Nachttour run has its final send: its 11:30 and 12:30 hourly slots do not send (the Tagtour run has none yet, so its hourly sends continue)
    # a Tagtour send without stops alone in its file: the file has no data rows, so it is not uploaded and the send succeeds right away
    When CT: the scheduler ticks at 2026-11-23T11:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount | IsExportInvoked |
      | hourlyT2   | T           | N          | S             | 0            | false           |

    When CT: the scheduler ticks at 2026-11-23T12:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount | IsExportInvoked |
      | hourlyT3   | T           | N          | S             | 0            | false           |

    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order2       | N                    |
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent |
      | planning1              | Y              |

    # at the cut-off slot the Nachttour sends nothing more; only the Tagtour final send is due
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount | IsExportInvoked |
      | finalT     | T           | Y          | S             | 0            | false           |
    And CT: CT_FinalSentAt of the tour instance of send finalT is set

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 1            |
      | nextT      | T           | N          | 0            |
    And CT: the outbound JSON of send "nextN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID |
      | 20261124-N-location-D-0-55500 | 24.42    | 2     | order2     |

  @Id:S34380_TC6
  Scenario: Order created after the final send goes into the next delivery day's run
  _Given order1 finally sent and locked
  _When order2 is created afterwards
  _Then no further send is due that day, and the next day's run has order2 only
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order2 | order2                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order2 | line_order2               | N             |

    When CT: the scheduler ticks at 2026-11-23T14:50
    Then CT: no new send exists

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 1            |
      | nextT      | T           | N          | 0            |
    And CT: the outbound JSON of send "nextN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID |
      | 20261124-N-location-D-0-55500 | 24.42    | 2     | order2     |

  @Id:S34380_TC7
  Scenario: Back-office release takes the order off the run: reactivation is allowed again and the order goes into the next delivery day's run
  _Given an order finally sent and locked
  _When the back-office releases the lock
  _Then the planning and schedule are reset, the order can be reactivated and the next day's run sends it
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK

    When CT: back-office releases order order1 with reason "customer postponed"
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_StopKey | CT_Status |
      | planning1              | N              | null       | O         |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | N                    |
    And the order identified by order1 is reactivated

    When the order identified by order1 is completed
    # the recompute started by the reactivation must be through before the tick, else it can re-process the reopened schedule
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | nextN      | N           | 1            |
      | nextT      | T           | 0            |

  @Id:S34380_TC27
  Scenario: Back-office release before the final send: the order is in no later send of the run, is not locked by its final send and goes into the next delivery day's run
  _Given order1 and order2 sent by the 10:30 hourly send
  _When the back office releases order1 at 14:00 and the final send runs at the cut-off and succeeds
  _Then the final file carries order2 only, order1 is neither finally sent nor locked, and the next day's run sends order1
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_order2 | order2                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
      | schedule_order2 | line_order2               | N             |
    When CT: the scheduler ticks at 2026-11-23T10:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | hourlyN    | N           | N          | P             | 1            |
      | hourlyT    | T           | N          | P             | 0            |
    And CT: the outbound JSON of send "hourlyN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID    |
      | 20261123-N-location-D-0-55500 | 72.42    | 6     | order1,order2 |

    # the response of Connect-Transport to the hourly file arrives within minutes
    When the CT upload of send "hourlyN" is reported OK

    When metasfresh has date and time 2026-11-23T14:00:00+01:00[Europe/Berlin]
    And CT: back-office releases order order1 with reason "customer postponed"
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_StopKey | CT_RunDate | CT_ReEntryFromRunDate |
      | planning1              | N              | null       | null       | 2026-11-23            |

    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    And CT: the outbound JSON of send "finalN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID |
      | 20261123-N-location-D-0-55500 | 24.42    | 2     | order2     |

    When the CT upload of send "finalN" is reported OK
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | N                    |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order2       | Y                    |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_StopKey | CT_ReEntryFromRunDate |
      | planning1              | N              | null       | 2026-11-23            |

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 1            |
      | nextT      | T           | N          | 0            |
    And CT: the outbound JSON of send "nextN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID |
      | 20261124-N-location-D-0-55500 | 48.00    | 4     | order1     |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_RunDate | CT_ReEntryFromRunDate |
      | planning1              | 2026-11-24 | null                  |

  @Id:S34380_TC8
  Scenario: An order without delivery planning gets its planning from the send
  _Given a Connect-Transport order whose shipper does not create delivery plannings
  _When the send runs
  _Then the planning exists and carries the stop key
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    Then CT: shipment schedule schedule_order1 has 0 active delivery plannings

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | hourlyN    | N           | 1            |
      | hourlyT    | T           | 0            |
    And CT: shipment schedule schedule_order1 has 1 active delivery plannings
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                    |
      | planning1              | 20261123-N-location-D-0-55500 |

  @Id:S34380_TC9
  Scenario: Connect-Transport re-upload after the cut-off is possible until picking starts: the file carries the finally sent order and an order entered after the cut-off, the late order is locked after the upload and the final-sent time stays; once picking started for order1 the re-upload is refused
  _Given order1 finally sent, then order2 entered after the cut-off
  _When "Connect-Transport re-upload" is run on the run and its upload succeeds, then picking starts for order1 and the re-upload is run again
  _Then the first file carries order1 and order2, order2 is locked and CT_FinalSentAt is unchanged; the second re-upload is refused because picking started, no send is created and nobody is notified
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    And CT: CT_FinalSentAt of the tour instance of send finalN is remembered

    # order2 is entered after the cut-off (14:30)
    When metasfresh has date and time 2026-11-23T15:00:00+01:00[Europe/Berlin]
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order2     | true    | customer                 | 2026-11-23  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order2 | order2                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order2 | line_order2               | N             |

    When metasfresh has date and time 2026-11-23T15:20:00+01:00[Europe/Berlin]
    And CT: "Connect-Transport re-upload" is run for the tour instance of send finalN
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | reUploadN  | N           | Y          | P             | 1            |
    And CT: the outbound JSON of send "reUploadN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID    |
      | 20261123-N-location-D-0-55500 | 72.42    | 6     | order1,order2 |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order2       | N                    |

    When the CT upload of send "reUploadN" is reported OK
    Then CT: CT_FinalSentAt of the tour instance of send finalN is still the remembered value
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order2       | Y                    |
    And CT: the current planning of shipment schedule schedule_order2 is loaded as planning2
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent |
      | planning2              | Y              |

    # picking starts for order1: from now on the run cannot be re-uploaded
    When CT: picking started for shipment schedule schedule_order1
    And metasfresh has date and time 2026-11-23T15:40:00+01:00[Europe/Berlin]
    Then CT: "Connect-Transport re-upload" for the tour instance of send finalN is rejected with de.metas.connecttransport.ReUploadPickingStarted
    And CT: no new send exists
    And CT: 0 notifications contain "changed after picking started"

  @Id:S34380_TC10
  Scenario: After a successful final send "send final now" is not offered; the re-upload leaves out a back-office released order and a CT-delivered order
  _Given order1, order2 and order3 finally sent; then order3 is released by the back office and CT reports order2 delivered
  _When "send final now" and then "Connect-Transport re-upload" are run on the run
  _Then "send final now" is rejected, and the re-upload carries order1 only; the released order3 stays unlocked
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order2 | order2                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order2 is completed
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order3     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order3 | order3                | tyreA                   | 1          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order3 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
      | schedule_order2 | line_order2               | N             |
      | schedule_order3 | line_order3               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK

    Then CT: "send final now" for the tour instance of send finalN is rejected with de.metas.connecttransport.RunAlreadyFinallySent
    And CT: no new send exists

    When CT: back-office releases order order3 with reason "customer postponed"
    And CT: the current planning of shipment schedule schedule_order2 is loaded as planning2
    And update M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planning2              | D         |

    When metasfresh has date and time 2026-11-23T15:20:00+01:00[Europe/Berlin]
    And CT: "Connect-Transport re-upload" is run for the tour instance of send finalN
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | reUploadN  | N           | Y          | P             | 1            |
    And CT: the outbound JSON of send "reUploadN" has stops:
      | stopKey                       | weightKg | space | C_Order_ID |
      | 20261123-N-location-D-0-55500 | 48.00    | 4     | order1     |

    When the CT upload of send "reUploadN" is reported OK
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order3       | N                    |

  @Id:S34380_TC11
  Scenario: The weekdays of the customer tours decide whether an order is in a run; a customer tour without weekdays holds its orders back
  _Given customer tours: Nachttour Mon/Wed/Fri, Tagtour Tuesday only, Nachttour every day and Nachttour without weekdays, one customer address on each
  _When the runs of Monday, Tuesday, Thursday and Friday are sent, Friday's also finally
  _Then Thursday's run lacks the Mon/Wed/Fri address, Friday's has it; the Tagtour address is in Monday's run (delivery Tuesday) and not in Tuesday's; the every-day address is in every run it is due; the address on the tour without weekdays is in no run and not reported
    Given metasfresh contains C_BPartners without locations:
      | Identifier    | IsCustomer | M_PricingSystem_ID |
      | mwfCustomer   | Y          | ps                 |
      | tueCustomer   | Y          | ps                 |
      | anyCustomer   | Y          | ps                 |
      | noDayCustomer | Y          | ps                 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier    | C_BPartner_ID.Identifier | OPT.IsBillToDefault | OPT.IsShipToDefault |
      | mwfLocation   | mwfCustomer              | true                | true                |
      | tueLocation   | tueCustomer              | true                | true                |
      | anyLocation   | anyCustomer              | true                | true                |
      | noDayLocation | noDayCustomer            | true                | true                |
    And metasfresh contains M_Tours:
      | Identifier | TourType |
      | mwfTour    | N        |
      | tueTour    | T        |
      | noDayTour  | N        |
    And metasfresh contains M_TourVersions:
      | Identifier          | M_Tour_ID         | ValidFrom  | IsWeekly | OnMonday | OnTuesday | OnWednesday | OnThursday | OnFriday | OnSaturday | OnSunday |
      | mwfTourV            | mwfTour           | 2026-01-01 | Y        | Y        | N         | Y           | N          | Y        | N          | N        |
      | tueTourV            | tueTour           | 2026-01-01 | Y        | N        | Y         | N           | N          | N        | N          | N        |
      | noDayTourV          | noDayTour         | 2026-01-01 | Y        | N        | N         | N           | N          | N        | N          | N        |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | mwfTourV           | mwfLocation            | N             | 10    |
      | tueTourV           | tueLocation            | N             | 10    |
      | customerNightTourV | anyLocation            | N             | 30    |
      | noDayTourV         | noDayLocation          | N             | 10    |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | orderMWF   | true    | mwfCustomer              | 2026-11-20  | mwfLocation                           | depot                         |
      | orderTue   | true    | tueCustomer              | 2026-11-20  | tueLocation                           | depot                         |
      | orderAny   | true    | anyCustomer              | 2026-11-20  | anyLocation                           | depot                         |
      | orderNoDay | true    | noDayCustomer            | 2026-11-20  | noDayLocation                         | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier      | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_orderMWF   | orderMWF              | tyreA                   | 4          | 2026-11-27       | depot                         | ctShipper                   |
      | line_orderTue   | orderTue              | tyreA                   | 3          | 2026-11-23       | depot                         | ctShipper                   |
      | line_orderAny   | orderAny              | tyreB                   | 2          | 2026-11-27       | depot                         | ctShipper                   |
      | line_orderNoDay | orderNoDay            | tyreB                   | 1          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by orderMWF is completed
    And the order identified by orderTue is completed
    And the order identified by orderAny is completed
    And the order identified by orderNoDay is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier          | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_orderMWF   | line_orderMWF             | N             |
      | schedule_orderTue   | line_orderTue             | N             |
      | schedule_orderAny   | line_orderAny             | N             |
      | schedule_orderNoDay | line_orderNoDay           | N             |

    # Monday: Tagtour delivery is Tuesday; the Nachttour orders of the Mon/Wed/Fri and the every-day address are dated Friday (arrival
    # morning of Thursday's run), so not yet due; the order of the address on the tour without weekdays is due but held back
    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | mondayN    | N           | 0            |
      | mondayT    | T           | 1            |
    And CT: the outbound JSON of send "mondayT" has stops:
      | stopKey                          | C_Order_ID |
      | 20261123-T-tueLocation-D-0-55500 | orderTue   |

    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "mondayN" is reported OK
    # Tuesday: Tagtour delivery is Wednesday - not a day of the Tagtour customer tour
    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | tuesdayN   | N           | 0            |
      | tuesdayT   | T           | 0            |

    # Thursday: the Mon/Wed/Fri tour does not run, the every-day tour does
    When CT: the scheduler ticks at 2026-11-26T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | thursdayN  | N           | 1            |
      | thursdayT  | T           | 0            |
    And CT: the outbound JSON of send "thursdayN" has stops:
      | stopKey                          | C_Order_ID |
      | 20261126-N-anyLocation-D-0-55500 | orderAny   |

    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "thursdayN" is reported OK
    # Friday: now the Mon/Wed/Fri address is in the run; the address on the tour without weekdays is still held back, also by the final
    # send, which does not report it (a tour without weekdays holds its orders back on purpose)
    When CT: the scheduler ticks at 2026-11-27T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | fridayN    | N           | 2            |
      | fridayT    | T           | 0            |
    And CT: the outbound JSON of send "fridayN" has stops:
      | stopKey                          | C_Order_ID |
      | 20261127-N-mwfLocation-D-0-55500 | orderMWF   |
      | 20261127-N-anyLocation-D-0-55500 | orderAny   |
    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "fridayN" is reported OK
    When CT: the scheduler ticks at 2026-11-27T14:40
    Then CT: the new sends are:
      | Identifier   | CT_TourType | IsCT_Final | CT_StopCount |
      | fridayFinalN | N           | Y          | 2            |
      | fridayFinalT | T           | Y          | 0            |
    And CT: 0 notifications contain "{order:orderNoDay}"

  @Id:S34380_TC12
  Scenario: Tagtour run on a Friday is keyed on Friday and delivers on Monday
  _Given a Tagtour customer's order due Monday
  _When Friday's run is sent
  _Then stop key and run date are Friday, the delivery date is Monday
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | dayCustomer              | 2026-11-20  | dayLocation                           | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-30       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |

    When CT: the scheduler ticks at 2026-11-27T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | fridayN    | N           | 0            |
      | fridayT    | T           | 1            |
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planning1
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_StopKey                       | CT_TourType | CT_RunDate | CT_DeliveryDate |
      | planning1              | 20261127-T-dayLocation-D-0-55500 | T           | 2026-11-27 | 2026-11-30      |
    And validate CT_Send:
      | CT_Send_ID | CT_RunDate | DeliveryDate |
      | fridayT    | 2026-11-27 | 2026-11-30   |

  @Id:S34380_TC13
  Scenario: Nightly re-entry resets open orders of a finished Tagtour run, keeps the lock, and lists waiting remainders
  _Given 2 Tagtour orders finally sent and locked; one planning is reported delivered by Connect-Transport (stub) while its schedule is still open
  _When the nightly run after the delivery day runs
  _Then the open order is reset (lock stays) and selected by the next run; the delivered one is not reset and is listed as waiting remainder, one notification, also on a night without resets
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | orderT     | true    | dayCustomer              | 2026-11-20  | dayLocation                           | depot                         |
      | orderD     | true    | dayCustomer              | 2026-11-20  | dayLocation                           | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_orderT | orderT                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_orderD | orderD                | tyreA                   | 3          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by orderT is completed
    And the order identified by orderD is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_orderT | line_orderT               | N             |
      | schedule_orderD | line_orderD               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 0            |
      | finalT     | T           | Y          | P             | 1            |
    When the CT upload of send "finalT" is reported OK
    And CT: the current planning of shipment schedule schedule_orderD is loaded as planningD
    And update M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planningD              | D         |

    When CT: the nightly re-entry runs at 2026-11-25T02:00
    And CT: the current planning of shipment schedule schedule_orderT is loaded as planningT
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_StopKey | CT_Status |
      | planningT              | N              | null       | O         |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_orderT       | Y                    |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_Status |
      | planningD              | Y              | D         |
    And CT: 1 notification contains "orders re-entered for picking: {order:orderT}; waiting remainders: {order:orderD}"

    When CT: the scheduler ticks at 2026-11-25T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 0            |
      | nextT      | T           | N          | 1            |
    And CT: the outbound JSON of send "nextT" has stops:
      | stopKey                          | C_Order_ID | space |
      | 20261125-T-dayLocation-D-0-55500 | orderT     | 4     |

    When CT: the nightly re-entry runs at 2026-11-26T02:00
    Then CT: 1 notification contains "orders re-entered for picking: -; waiting remainders: {order:orderD}"
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_Status |
      | planningD              | Y              | D         |

  @Id:S34380_TC14
  Scenario: Selection of a run: other shipper, address on no customer tour, delivery stop, future and out-of-stock orders are out; overdue orders are in
  _Given 7 open orders of Connect-Transport and other shippers / addresses, one of them for a product without stock at the depot
  _When the final send runs
  _Then only the due orders of addresses on a customer tour with stock are sent, the order of the address on no customer tour is reported by the final send of each run, the order without stock is not reported
    Given metasfresh contains C_BPartner_Locations:
      | Identifier      | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault |
      | noTourLocation  | customer                 | 4000000000028 | false               | false               |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | oSent      | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | oOverdue   | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | oFuture    | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | oOther     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | oNoTour   | true    | customer                 | 2026-11-20  | noTourLocation                        | depot                         |
      | oStop      | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | oNoStock   | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier    | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_oSent    | oSent                 | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_oOverdue | oOverdue              | tyreB                   | 2          | 2026-11-20       | depot                         | ctShipper                   |
      | line_oFuture  | oFuture               | tyreA                   | 1          | 2026-11-30       | depot                         | ctShipper                   |
      | line_oOther   | oOther                | tyreA                   | 1          | 2026-11-23       | depot                         | otherShipper                |
      | line_oNoTour | oNoTour              | tyreA                   | 1          | 2026-11-23       | depot                         | ctShipper                   |
      | line_oStop    | oStop                 | tyreA                   | 1          | 2026-11-23       | depot                         | ctShipper                   |
      | line_oNoStock | oNoStock              | tyreC                   | 1          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by oSent is completed
    And the order identified by oOverdue is completed
    And the order identified by oFuture is completed
    And the order identified by oOther is completed
    And the order identified by oNoTour is completed
    And the order identified by oStop is completed
    And the order identified by oNoStock is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier        | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_oSent    | line_oSent                | N             |
      | schedule_oOverdue | line_oOverdue             | N             |
      | schedule_oFuture  | line_oFuture              | N             |
      | schedule_oOther   | line_oOther               | N             |
      | schedule_oNoTour | line_oNoTour             | N             |
      | schedule_oStop    | line_oStop                | N             |
      | schedule_oNoStock | line_oNoStock             | N             |
    And update shipment schedules
      | M_ShipmentSchedule_ID | IsDeliveryStop |
      | schedule_oStop        | Y              |

    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | finalN     | N           | Y          | 1            |
      | finalT     | T           | Y          | 0            |
    And CT: the outbound JSON of send "finalN" has stops:
      | stopKey                       | weightKg | space | itemCount | C_Order_ID     |
      | 20261123-N-location-D-0-55500 | 72.42    | 6     | 2         | oSent,oOverdue |
    # an address on no customer tour (and an order without tour type) belongs to no run: the final send of each run reports it
    And CT: 2 notifications contain "the delivery address is on no tour with a tour type: orders {order:oNoTour}"
    And CT: 0 notifications contain "{order:oNoStock}"

  @Id:S34380_TC15
  Scenario: Failed final upload: no lock, the retry 5 minutes later succeeds and locks
  _Given an order whose final upload failed
  _When the retry slot 5 minutes later succeeds
  _Then the first send is in error and nothing was locked; the retry locks the order
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported failed with "SFTP connection refused"
    Then validate CT_Send:
      | CT_Send_ID | CT_SendStatus | ErrorMsg                |
      | finalN     | E             | SFTP connection refused |
      | finalT     | E             | SFTP connection refused |
    # one notice per run of the file: the final send of each run failed and is retried
    And CT: 1 notification contains "of run 2026-11-23 N failed: SFTP connection refused"
    And CT: 1 notification contains "of run 2026-11-23 T failed: SFTP connection refused"
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | N                    |

    # the failed file carried the final sends of both runs: both are retried, again in one file
    When CT: the scheduler ticks at 2026-11-23T14:45
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | retryN     | N           | Y          | P             | 1            |
      | retryT     | T           | Y          | P             | 0            |
    When the CT upload of send "retryN" is reported OK
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |

  @Id:S34380_TC41
  Scenario: Final upload partly imported ("Import failed"): counts as sent, the run is locked, no retry, the notice names the failing stop
  _Given an order whose final upload was answered with HTTP 500 and the reason "Import failed"
  _When the retry slot 5 minutes later is reached
  _Then the send is sent (S), the order is locked, no retry send is created, and the notice lists the failing stop with Connect-Transport's error text
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is answered with HTTP 500 and the body:
      """
      {"result":[{"order_key":"A_20261123-N-1-D-0-55500","returncode":1302,"error":"Unknown ORDER_KEY"}],"reason":"Import failed"}
      """
    Then validate CT_Send:
      | CT_Send_ID | CT_SendStatus |
      | finalN     | S             |
      | finalT     | S             |
    # only the run with stops had anything in the file: the empty day run gets no "imported partly" notice
    And CT: 1 notification contains "was imported partly, failed orders: 20261123-N-1-D-0-55500 (1302): Unknown ORDER_KEY; failed tours: -"
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y           |
    When CT: the scheduler ticks at 2026-11-23T14:45
    Then CT: no new send exists

  @Id:S34380_TC42
  Scenario: Final upload without any answer: after the read timeout the result is unknown (U), the run is locked, no retry, the dispatcher is notified
  _Given an order whose final upload got no answer
  _When the scheduler ticks 17 minutes after the upload (read timeout 900 s plus a margin of 60 s)
  _Then the sends are U, the order is locked, no retry send is created, and one notice per run says the result is unknown
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    # 5 minutes later the upload still awaits its answer: nothing happens
    When CT: the scheduler ticks at 2026-11-23T14:45
    Then CT: no new send exists
    And validate CT_Send:
      | CT_Send_ID | CT_SendStatus |
      | finalN     | P             |
    When CT: the scheduler ticks at 2026-11-23T14:57
    Then validate CT_Send:
      | CT_Send_ID | CT_SendStatus |
      | finalN     | U             |
      | finalT     | U             |
    # one notice per run of the file: the final send of each run is result unknown
    And CT: 2 notifications contain "result unknown"
    # each notice names the run of the file
    And CT: 1 notification contains "of run 2026-11-23 N: result unknown"
    And CT: 1 notification contains "of run 2026-11-23 T: result unknown"
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y           |
    And CT: CT_FinalSentAt of the tour instance of send finalN is set
    And CT: no new send exists

  @Id:S34380_TC43
  Scenario: Final upload rejected for good (HTTP 400): status R, nothing is locked, the final send is not retried, the dispatcher is notified
  _Given an order whose final upload was answered with HTTP 400
  _When the retry slot 5 minutes later is reached
  _Then the sends are R, the order is not locked, no retry send is created, and one notice per run names the reason
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is answered with HTTP 400 and the body:
      """
      {"status":"400 Bad Request","reason":"Invalid token"}
      """
    Then validate CT_Send:
      | CT_Send_ID | CT_SendStatus |
      | finalN     | R             |
      | finalT     | R             |
    # one notice per run of the file: the final send of each run is rejected
    And CT: 2 notifications contain "HTTP 400: Invalid token"
    # each notice names the run of the file
    And CT: 1 notification contains "of run 2026-11-23 N: HTTP 400: Invalid token"
    And CT: 1 notification contains "of run 2026-11-23 T: HTTP 400: Invalid token"
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | N           |
    When CT: the scheduler ticks at 2026-11-23T14:45
    Then CT: no new send exists

  @Id:S34380_TC16
  Scenario: Final send still failing at the deadline: one deadline notification, no lock
  _Given an order whose final upload failed
  _When the deadline (cut-off + 60 minutes) has passed without success
  _Then one deadline notification is created, however often the scheduler runs, and nothing is locked
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    And the CT upload of send "finalN" is reported failed with "SFTP connection refused"

    When CT: the scheduler ticks at 2026-11-23T15:31
    And CT: the scheduler ticks at 2026-11-23T15:36
    Then CT: 1 notification contains "final send of run 2026-11-23 N has not succeeded before its deadline"
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | N                    |

  @Id:S34380_TC17
  Scenario: A copied sales order keeps the tour-type override and carries no Connect-Transport state
  _Given a sent order with the tour-type override T
  _When the order is copied and the copy completed
  _Then the copy has the override, its schedule is not locked and has no CT state or planning, and the copied order is not Connect-Transport relevant
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And update order
      | C_Order_ID | TourType |
      | order1     | T        |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | hourlyN    | N           | 0            |
      | hourlyT    | T           | 1            |
    And CT: the order order1 is Connect-Transport relevant

    When C_Order is cloned
      | C_Order_ID.Identifier | ClonedOrder.C_Order_ID.Identifier |
      | order1                | copy                              |
    Then validate the created orders
      | C_Order_ID | TourType |
      | copy       | T        |
    When the order identified by copy is completed
    And load C_OrderLines from C_Order:
      | C_Order_ID | C_OrderLine_ID |
      | copy       | copyLine       |
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier   | C_OrderLine_ID | IsToRecompute |
      | copySchedule | copyLine       | N             |
    Then validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | copySchedule          | N                    |
    And CT: the order copy is not Connect-Transport relevant
    And CT: shipment schedule copySchedule has 0 active delivery plannings

  @Id:S34380_TC18
  Scenario: Remainder release: delivered planning stays, the open rest gets a new planning and goes into the next run; it is no longer a waiting remainder
  _Given an order of 4 finally sent, its planning reported delivered (stub), and a shipment completed for 2
  _When the back-office releases the order
  _Then the delivered planning is unchanged, a new current planning of 2 exists, the next run sends 2 pieces with a new key, and the nightly run does not list it as waiting remainder
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And update shipment schedules
      | M_ShipmentSchedule_ID | QtyToDeliver_Override |
      | schedule_order1       | 2                     |
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID | QtyOrdered | QtyToDeliver_Override |
      | schedule_order1       | 4          | 2                     |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    And the CT upload of send "finalN" is reported OK
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planningD
    And update M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planningD              | D         |
    And shipment is generated for the following shipment schedule
      | M_ShipmentSchedule_ID | M_InOut_ID |
      | schedule_order1       | shipment1  |
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID | QtyDelivered |
      | schedule_order1       | 2            |

    When CT: back-office releases order order1 with reason "rest postponed"
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | IsCT_FinalSent | CT_Status |
      | planningD              | Y              | D         |
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planningNew
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | PlannedLoadedQuantity | IsCT_FinalSent | CT_StopKey |
      | planningNew            | 2                     | N              | null       |
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | N                    |

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | nextN      | N           | 1            |
      | nextT      | T           | 0            |
    And CT: the outbound JSON of send "nextN" has stops:
      | stopKey                       | space | weightKg | C_Order_ID |
      | 20261124-N-location-D-0-55500 | 2     | 24.00    | order1     |
    When CT: the nightly re-entry runs at 2026-11-25T02:00
    Then CT: 0 notifications contain "waiting remainders: {order:order1}"

  @Id:S34380_TC19
  Scenario: Remainder release is refused when nothing was shipped yet
  _Given an order finally sent and reported delivered (stub) with nothing shipped
  _When the back-office releases the order
  _Then the release is refused with the 'complete the shipment first' message, nothing changes, and the next run does not send it
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    And the CT upload of send "finalN" is reported OK
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planningD
    And update M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planningD              | D         |

    Then CT: back-office release of order order1 is refused with de.metas.connecttransport.ReleaseDeliveredCompleteShipmentFirst
    And CT: shipment schedule schedule_order1 has 1 active delivery plannings
    And validate shipment schedules:
      | M_ShipmentSchedule_ID | IsDeliveryDataLocked |
      | schedule_order1       | Y                    |

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | CT_StopCount |
      | nextN      | N           | 0            |
      | nextT      | T           | 0            |

  @Id:S34380_TC20
  Scenario: Remainder release is refused while a shipment of the delivered order is still a draft
  _Given an order finally sent and reported delivered (stub), with the shipment of the delivered 2 still in draft (not completed)
  _When the back-office releases the order
  _Then the release is refused with the 'shipment in draft' message and no new planning is created
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And update shipment schedules
      | M_ShipmentSchedule_ID | QtyToDeliver_Override |
      | schedule_order1       | 2                     |
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID | QtyOrdered | QtyToDeliver_Override |
      | schedule_order1       | 4          | 2                     |
    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 1            |
      | finalT     | T           | Y          | P             | 0            |
    And the CT upload of send "finalN" is reported OK
    And CT: the current planning of shipment schedule schedule_order1 is loaded as planningD
    And update M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status |
      | planningD              | D         |
    And shipment is generated for the following shipment schedule
      | M_ShipmentSchedule_ID | M_InOut_ID | isCompleteShipment |
      | schedule_order1       | shipment1  | false              |

    Then CT: back-office release of order order1 is refused with de.metas.connecttransport.ReleaseDeliveredShipmentInDraft
    And CT: shipment schedule schedule_order1 has 1 active delivery plannings

  @Id:S34380_TC28
  Scenario: A partly stocked order line is sent with the available quantity; the rest goes with a later run once the stock arrives
  _Given an order of 4 pieces of a product of which only 2 are in stock at the depot
  _When the 07:30 slot is due, then 2 more pieces are put into stock and the 08:30 slot is due
  _Then the first send carries 2 pieces (weight and space of 2), the second one all 4
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreC                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And the following virtual inventory is created
      | M_HU_ID.Identifier | QtyToBeAdded | M_ShipmentSchedule_ID.Identifier | M_Product_ID.Identifier |
      | hu_stock1          | 2            | schedule_order1                  | tyreC                   |
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID | QtyOrdered | QtyToDeliver |
      | schedule_order1       | 4          | 2            |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | hourlyN    | N           | N          | 1            |
      | hourlyT    | T           | N          | 0            |
    And CT: the outbound JSON of send "hourlyN" has stops:
      | stopKey                       | weightKg | space | itemCount | C_Order_ID |
      | 20261123-N-location-D-0-55500 | 20.00    | 2     | 1         | order1     |

    When the following virtual inventory is created
      | M_HU_ID.Identifier | QtyToBeAdded | M_ShipmentSchedule_ID.Identifier | M_Product_ID.Identifier |
      | hu_stock2          | 2            | schedule_order1                  | tyreC                   |
    And after not more than 60s, validate shipment schedules:
      | M_ShipmentSchedule_ID | QtyOrdered | QtyToDeliver |
      | schedule_order1       | 4          | 4            |
    # Connect-Transport takes the next file only after the response to the previous one
    When the CT upload of send "hourlyN" is reported OK
    And CT: the scheduler ticks at 2026-11-23T08:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | hourly2N   | N           | N          | 1            |
      | hourly2T   | T           | N          | 0            |
    And CT: the outbound JSON of send "hourly2N" has stops:
      | stopKey                       | weightKg | space | itemCount | C_Order_ID |
      | 20261123-N-location-D-0-55500 | 40.00    | 4     | 1         | order1     |

  @Id:S34380_TC29
  Scenario: ITEM_DESCRIPTION starts with the customer's order reference when the order has one, else with the order number
  _Given two orders of one customer address, the first with the customer's order reference PO-4711, the second without
  _When the 07:30 slot is due
  _Then the upload file gives PO-4711 as order reference of the first order's item and the order number for the second one
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier | OPT.POReference |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         | PO-4711         |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_order2 | order2                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
      | schedule_order2 | line_order2               | N             |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | hourlyN    | N           | N          | 1            |
      | hourlyT    | T           | N          | 0            |
    And CT: the upload file of send "hourlyN" has stops:
      | stopKey                       | C_Order_ID    | orderReferences          |
      | 20261123-N-location-D-0-55500 | order1,order2 | PO-4711,{order:order2}   |

  @Id:S34380_TC30
  Scenario: The runs of one time slot go out in one upload file; its upload result applies to the sends of both runs
  _Given an order for the Nachttour and one for the Tagtour of the run day
  _When the 07:30 slot is due and the upload of its file is reported OK
  _Then one send per run is created, both in one file whose stops keep their own tour type; the OK marks both sends succeeded
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | dayOrder1  | true    | dayCustomer              | 2026-11-20  | dayLocation                           | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier     | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1    | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_dayOrder1 | dayOrder1             | tyreB                   | 2          | 2026-11-24       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by dayOrder1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier         | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1    | line_order1               | N             |
      | schedule_dayOrder1 | line_dayOrder1            | N             |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount | IsExportInvoked |
      | hourlyN    | N           | N          | P             | 1            | Y               |
      | hourlyT    | T           | N          | P             | 1            | Y               |
    And CT: the sends hourlyN,hourlyT are uploaded in one file
    And CT: the upload file of send "hourlyN" has stops:
      | stopKey                          | tourType | C_Order_ID |
      | 20261123-N-location-D-0-55500    | N        | order1     |
      | 20261123-T-dayLocation-D-0-55500 | T        | dayOrder1  |

    When the CT upload of send "hourlyN" is reported OK
    Then validate CT_Send:
      | CT_Send_ID | CT_SendStatus |
      | hourlyN    | S             |
      | hourlyT    | S             |

  @Id:S34380_TC56
  Scenario: A delivery address without postcode is not held back: its stop is in the file, the final send tells the dispatcher which address it is
  _Given an order for an address with street and city but without postcode, and an order for an address with postcode, both for today's Nachttour
  _When the final send runs
  _Then both stops are in the upload file, and the dispatcher gets a warning that names the address without postcode and its order, not the other one (no AD_Issue: nothing failed)
    # the dispatcher role: System Administrator, a role of the user metasfresh
    Given temporarily set sys config int value 0 for sys config 'de.metas.connecttransport.NotifyRoleId'
    And metasfresh contains C_BPartner_Locations:
      | Identifier       | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1            | City   |
      | noPostalLocation | customer                 | 4000000000035 | false               | false               | Postfreie Strasse 7 | Ortlos |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | noPostalLocation       | N             | 20    |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | orderNoPc  | true    | customer                 | 2026-11-20  | noPostalLocation                      | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier     | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1    | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_orderNoPc | orderNoPc             | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by orderNoPc is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier         | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1    | line_order1               | N             |
      | schedule_orderNoPc | line_orderNoPc            | N             |

    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | finalN     | N           | Y          | 2            |
      | finalT     | T           | Y          | 0            |
    And CT: the upload file of send "finalN" has stops:
      | stopKey                               | C_Order_ID |
      | 20261123-N-location-D-0-55500         | order1     |
      | 20261123-N-noPostalLocation-D-0-55500 | orderNoPc  |
    And CT: 0 notifications contain "addresses without postcode"
    And CT: 1 user notice de.metas.connecttransport.PostalMissing with severity Warning contains "Postfreie Strasse 7, Ortlos: {order:orderNoPc}"
    And CT: 0 user notices de.metas.connecttransport.PostalMissing with severity Warning contains "Musterstrasse 5"

  @Id:S34380_TC57
  Scenario: A stop carries the geo coordinates of its delivery address, and none when the address has none
  _Given an order for an address with latitude and longitude, and an order for an address without coordinates, both for today's Nachttour
  _When the 07:30 slot is due
  _Then the upload file has both stops, the first with the address coordinates, the second with none
    Given metasfresh contains C_BPartner_Locations:
      | Identifier  | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1         | Postal | City     | Latitude  | Longitude |
      | geoLocation | customer                 | 4000000000057 | false               | false               | Koordinatenweg 1 | 11111  | Geostadt | 48.137154 | 11.576124 |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | geoLocation            | N             | 20    |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | location                              | depot                         |
      | orderGeo   | true    | customer                 | 2026-11-20  | geoLocation                           | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier    | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1   | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_orderGeo | orderGeo              | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by orderGeo is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier        | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1   | line_order1               | N             |
      | schedule_orderGeo | line_orderGeo             | N             |

    When CT: the scheduler ticks at 2026-11-23T07:35

    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | hourlyN    | N           | N          | 2            |
      | hourlyT    | T           | N          | 0            |
    And CT: the upload file of send "hourlyN" has stops:
      | stopKey                          | latitude  | longitude | C_Order_ID |
      | 20261123-N-location-D-0-55500    | null      | null      | order1     |
      | 20261123-N-geoLocation-D-0-55500 | 48.137154 | 11.576124 | orderGeo   |

  @Id:S34380_TC61
  Scenario: A return pickup at an address with a delivery in the run goes into the hourly file as its own pickup stop and is sent
  _Given an order and a return pickup of 2 tyres at the same address with coordinates, for today's Nachttour, and a drop-off permission text
  _When the 07:30 slot is due
  _Then the file has the delivery stop and a pickup stop (-P- key, the address coordinates, the delivery's depot, no drop-off permission, the item references the pickup), and the pickup is sent and keyed
    Given set sys config String value Abstellgenehmigung for sys config de.metas.connecttransport.DropOffPermissionText
    And metasfresh contains C_BPartner_Locations:
      | Identifier     | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1      | Postal | City       | Latitude  | Longitude |
      | pickupLocation | customer                 | 4000000000061 | false               | false               | Rueckweg 7    | 22222  | Rueckstadt | 50.110922 | 8.682127  |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | pickupLocation         | N             | 20    |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | pickupLocation                        | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup1    | customer      | pickupLocation         | tyreA        | 2   |

    When CT: the scheduler ticks at 2026-11-23T07:35

    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | hourlyN    | N           | N          | P             | 2            |
      | hourlyT    | T           | N          | P             | 0            |
    And CT: the upload file of send "hourlyN" has stops:
      | stopKey                             | direction | latitude  | longitude | depotPlaceId | dropOffPermission  | itemCount | orderReferences  | orderNos         | M_ReturnPickup_ID | C_Order_ID |
      | 20261123-N-pickupLocation-D-0-55500 | D         | 50.110922 | 8.682127  | 0-55500      | Abstellgenehmigung | 1         | {order:order1}   |                  | null              | order1     |
      | 20261123-N-pickupLocation-P-0-55500 | P         | 50.110922 | 8.682127  | 0-55500      | null               | 1         | {pickup:pickup1} | {pickup:pickup1} | pickup1           |            |
    # the pickup counts its weight (2 x 12 kg), but no space
    And CT: the outbound JSON of send "hourlyN" has stops:
      | stopKey                             | weightKg | space | itemCount |
      | 20261123-N-pickupLocation-D-0-55500 | 48.00    | 4     | 1         |
      | 20261123-N-pickupLocation-P-0-55500 | 24.00    | 0     | 1         |
    And CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                          | CT_RunDate | CT_TourType | IsCT_FinalSent |
      | pickup1           | S                  | 20261123-N-pickupLocation-P-0-55500 | 2026-11-23 | N           | N              |

  @Id:S34380_TC62
  Scenario: A return pickup without a delivery to its address stays open; a later run with a delivery to that address sends it
  _Given a return pickup at an address with no order in today's run
  _When the 07:30 slot and the final send are due, then an order for that address arrives and the next day's 07:30 slot is due
  _Then today's files have no stop and the pickup stays open; the next day's file has the delivery and the pickup stop, and the pickup is sent
    Given metasfresh contains C_BPartner_Locations:
      | Identifier     | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1      | Postal | City       | Latitude  | Longitude |
      | pickupLocation | customer                 | 4000000000062 | false               | false               | Rueckweg 7    | 22222  | Rueckstadt | 50.110922 | 8.682127  |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | pickupLocation         | N             | 20    |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup1    | customer      | pickupLocation         | tyreA        | 3   |

    # a file without data rows is not uploaded: its sends are sent (S) at once
    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | hourlyN    | N           | N          | S             | 0            |
      | hourlyT    | T           | N          | S             | 0            |
    And CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey | CT_RunDate | IsCT_FinalSent |
      | pickup1           | O                  | null       | null       | N              |

    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | S             | 0            |
      | finalT     | T           | Y          | S             | 0            |
    And CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey | IsCT_FinalSent |
      | pickup1           | O                  | null       | N              |

    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-23  | pickupLocation                        | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreB                   | 2          | 2026-11-24       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |

    When CT: the scheduler ticks at 2026-11-24T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_StopCount |
      | nextN      | N           | N          | 2            |
      | nextT      | T           | N          | 0            |
    And CT: the upload file of send "nextN" has stops:
      | stopKey                             | direction | M_ReturnPickup_ID | C_Order_ID |
      | 20261124-N-pickupLocation-D-0-55500 | D         | null              | order1     |
      | 20261124-N-pickupLocation-P-0-55500 | P         | pickup1           |            |
    And CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                          | CT_RunDate | IsCT_FinalSent |
      | pickup1           | S                  | 20261124-N-pickupLocation-P-0-55500 | 2026-11-24 | N              |

  @Id:S34380_TC63
  Scenario: When the delivery leaves the run before the final send, its return pickup leaves the next file with it and is open again
  _Given an order and a return pickup at the same address, and an order to another address, all in the 07:30 file
  _When the order at the pickup's address is voided and the 08:30 slot is due
  _Then the next file has the other order only, neither the voided order nor the pickup, and the pickup is open again without a stop key
    Given metasfresh contains C_BPartner_Locations:
      | Identifier     | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1      | Postal | City       | Latitude  | Longitude |
      | pickupLocation | customer                 | 4000000000063 | false               | false               | Rueckweg 7    | 22222  | Rueckstadt | 50.110922 | 8.682127  |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | pickupLocation         | N             | 20    |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | pickupLocation                        | depot                         |
      | order2     | true    | customer                 | 2026-11-20  | location                              | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
      | line_order2 | order2                | tyreB                   | 2          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And the order identified by order2 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
      | schedule_order2 | line_order2               | N             |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup1    | customer      | pickupLocation         | tyreA        | 1   |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | firstN     | N           | N          | P             | 3            |
      | firstT     | T           | N          | P             | 0            |
    And CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                          |
      | pickup1           | S                  | 20261123-N-pickupLocation-P-0-55500 |

    When the order identified by order1 is voided
    And the shipment schedule identified by schedule_order1 is processed after not more than 60 seconds
    And the CT upload of send "firstN" is reported OK
    And CT: the scheduler ticks at 2026-11-23T08:35

    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | secondN    | N           | N          | P             | 1            |
      | secondT    | T           | N          | P             | 0            |
    And CT: the upload file of send "secondN" has stops:
      | stopKey                       | direction | M_ReturnPickup_ID | C_Order_ID |
      | 20261123-N-location-D-0-55500 | D         | null              | order2     |
    And CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey | CT_RunDate | CT_TourType | IsCT_FinalSent |
      | pickup1           | O                  | null       | null       | null        | N              |

  @Id:S34380_TC64
  Scenario: The final send locks the return pickup with its run; the re-upload of the run carries it again
  _Given an order and a return pickup at the same address
  _When the final send is made and its upload is reported OK, then "Connect-Transport re-upload" is run on the run
  _Then the pickup is finally sent and keyed, and the re-upload file has the delivery and the pickup stop again
    Given metasfresh contains C_BPartner_Locations:
      | Identifier     | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1      | Postal | City       | Latitude  | Longitude |
      | pickupLocation | customer                 | 4000000000064 | false               | false               | Rueckweg 7    | 22222  | Rueckstadt | 50.110922 | 8.682127  |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | pickupLocation         | N             | 20    |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | pickupLocation                        | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup1    | customer      | pickupLocation         | tyreA        | 4   |

    When CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                          | IsCT_FinalSent |
      | pickup1           | S                  | 20261123-N-pickupLocation-P-0-55500 | Y              |

    When metasfresh has date and time 2026-11-23T15:20:00+01:00[Europe/Berlin]
    And CT: "Connect-Transport re-upload" is run for the tour instance of send finalN
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | reUploadN  | N           | Y          | P             | 2            |
    And CT: the upload file of send "reUploadN" has stops:
      | stopKey                             | direction | M_ReturnPickup_ID | C_Order_ID |
      | 20261123-N-pickupLocation-D-0-55500 | D         | null              | order1     |
      | 20261123-N-pickupLocation-P-0-55500 | P         | pickup1           |            |
    When the CT upload of send "reUploadN" is reported OK
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey                          | IsCT_FinalSent |
      | pickup1           | S                  | 20261123-N-pickupLocation-P-0-55500 | Y              |

  @Id:S34380_TC68
  Scenario: Cancelling a return pickup: an open one at once, a sent one leaves the next file, a finally sent one only after its delivery date without a result
  _Given an open return pickup at an address without a delivery, and a return pickup with a delivery to its address in the 07:30 file
  _When both are cancelled, the 08:30 slot is due, then a new pickup goes with the final send and is cancelled before and after its delivery date
  _Then the cancelled pickups are X and leave the next file; the finally sent one is refused before its delivery date and cancelled after it
    Given metasfresh contains C_BPartner_Locations:
      | Identifier     | C_BPartner_ID.Identifier | GLN           | OPT.IsBillToDefault | OPT.IsShipToDefault | Address1   | Postal | City       | Latitude  | Longitude |
      | pickupLocation | customer                 | 4000000000068 | false               | false               | Rueckweg 7 | 22222  | Rueckstadt | 50.110922 | 8.682127  |
    And metasfresh contains M_TourVersionLines:
      | M_TourVersion_ID   | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | customerNightTourV | pickupLocation         | N             | 20    |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.C_BPartner_Location_ID.Identifier | OPT.M_Warehouse_ID.Identifier |
      | order1     | true    | customer                 | 2026-11-20  | pickupLocation                        | depot                         |
    And metasfresh contains C_OrderLines:
      | Identifier  | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.DatePromised | OPT.M_Warehouse_ID.Identifier | OPT.M_Shipper_ID.Identifier |
      | line_order1 | order1                | tyreA                   | 4          | 2026-11-23       | depot                         | ctShipper                   |
    And the order identified by order1 is completed
    And after not more than 30s, M_ShipmentSchedules are found:
      | Identifier      | C_OrderLine_ID.Identifier | IsToRecompute |
      | schedule_order1 | line_order1               | N             |
    And CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickupOpen | customer      | location               | tyreB        | 1   |
      | pickup1    | customer      | pickupLocation         | tyreA        | 2   |

    When CT: the return pickup pickupOpen is cancelled
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey |
      | pickupOpen        | X                  | null       |

    When CT: the scheduler ticks at 2026-11-23T07:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | firstN     | N           | N          | P             | 2            |
      | firstT     | T           | N          | P             | 0            |

    # sent, not finally: cancelled, and the next file of the run leaves it out (CT deletes it)
    When CT: the return pickup pickup1 is cancelled
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey |
      | pickup1           | X                  | null       |
    When the CT upload of send "firstN" is reported OK
    And CT: the scheduler ticks at 2026-11-23T08:35
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | secondN    | N           | N          | P             | 1            |
      | secondT    | T           | N          | P             | 0            |
    And CT: the upload file of send "secondN" has stops:
      | stopKey                             | direction | M_ReturnPickup_ID | C_Order_ID |
      | 20261123-N-pickupLocation-D-0-55500 | D         | null              | order1     |

    # finally sent: refused until its delivery date (24.11.) has passed without a result
    Given CT: metasfresh contains M_ReturnPickups:
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | M_Product_ID | Qty |
      | pickup2    | customer      | pickupLocation         | tyreA        | 3   |
    When the CT upload of send "secondN" is reported OK
    And CT: the scheduler ticks at 2026-11-23T14:40
    Then CT: the new sends are:
      | Identifier | CT_TourType | IsCT_Final | CT_SendStatus | CT_StopCount |
      | finalN     | N           | Y          | P             | 2            |
      | finalT     | T           | Y          | P             | 0            |
    When the CT upload of send "finalN" is reported OK
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | IsCT_FinalSent |
      | pickup2           | S                  | Y              |
    And CT: cancelling the return pickup pickup2 is refused with de.metas.connecttransport.ReturnPickupFinallySent
    When metasfresh has date and time 2026-11-24T18:00:00+01:00[Europe/Berlin]
    Then CT: cancelling the return pickup pickup2 is refused with de.metas.connecttransport.ReturnPickupFinallySent
    When metasfresh has date and time 2026-11-25T08:00:00+01:00[Europe/Berlin]
    And CT: the return pickup pickup2 is cancelled
    Then CT: validate M_ReturnPickup:
      | M_ReturnPickup_ID | ReturnPickupStatus | CT_StopKey |
      | pickup2           | X                  | null       |
