@from:cucumber
@allure.label.epic:E0140_Purchasing
@allure.label.feature:F00600_Purchase_Order
@ghActions:run_on_executor7
Feature: Purchase order — tour and hand-entered preparation date are kept when a line is entered
  ## A purchase order's header tour must survive editing the delivery date and entering order lines,
  ## and a hand-entered PreparationDate must not be replaced when a line is entered.
  ## Delivery days exist for every day 2022-06-02 .. 2022-06-20 (10:00 Berlin).

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2022-06-01T13:30:13+02:00[Europe/Berlin]
    And temporarily set sys config String value 'Y' for sys config 'de.metas.tourplanning.api.impl.OrderDeliveryDay.Fallback_PreparationDate'
    And temporarily set sys config int value -24 for sys config 'de.metas.tourplanning.api.impl.OrderDeliveryDay.Fallback_PreparationDate_Offset_Hours'

    And metasfresh contains M_Products:
      | Identifier |
      | p0         |
      | p0b        |
      | p5         |
    And metasfresh contains M_PricingSystems
      | Identifier |
      | ps         |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID | C_Currency.ISO_Code | SOTrx | IsTaxIncluded | PricePrecision |
      | pl         | ps                 | EUR                 | false | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | plv        | pl             |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_p0      | plv                    | p0           | 10.00    | PCE               | Normal                        |
      | pp_p0b     | plv                    | p0b          | 10.00    | PCE               | Normal                        |
      | pp_p5      | plv                    | p5           | 10.00    | PCE               | Normal                        |

    And metasfresh contains C_BPartners without locations:
      | Identifier | IsVendor | M_PricingSystem_ID | PO_TransportDays |
      | vendorPO   | Y        | ps                 | 0                |
    And metasfresh contains C_BPartner_Product
      | C_BPartner_ID | M_Product_ID | DeliveryTime_Promised |
      | vendorPO      | p5           | 5                     |
    And metasfresh contains C_BPartner_Locations:
      | Identifier    | GLN           | C_BPartner_ID | IsShipToDefault | IsBillToDefault |
      | locDelivered  | 4000000000010 | vendorPO      | Y               | Y               |
      | locDelivered2 | 4000000000027 | vendorPO      | N               | N               |
      | locFetched    | 4000000000034 | vendorPO      | N               | N               |

    And metasfresh contains M_Tours:
      | Identifier    |
      | tourDelivered |
      | tourFetched   |
    And metasfresh contains M_TourVersions:
      | Identifier | M_Tour_ID     | ValidFrom  |
      | tvDelivered | tourDelivered | 2022-01-01 |
      | tvFetched   | tourFetched   | 2022-01-01 |
    And metasfresh contains M_TourVersionLines:
      | Identifier | M_TourVersion_ID | C_BPartner_Location_ID | IsToBeFetched | SeqNo |
      | tvlDelivered  | tvDelivered | locDelivered  | false | 10 |
      | tvlDelivered2 | tvDelivered | locDelivered2 | false | 20 |
      | tvlFetched    | tvFetched   | locFetched    | true  | 10 |
    And metasfresh contains M_DeliveryDays:
      | Identifier | C_BPartner_Location_ID | M_Tour_ID | M_TourVersion_ID | DeliveryDate | DeliveryDateTimeMax | IsToBeFetched |
      | ddA_2 | locDelivered | tourDelivered | tvDelivered | 2022-06-02T08:00:00Z | 2022-06-02T08:00:00Z | false |
      | ddA_3 | locDelivered | tourDelivered | tvDelivered | 2022-06-03T08:00:00Z | 2022-06-03T08:00:00Z | false |
      | ddA_4 | locDelivered | tourDelivered | tvDelivered | 2022-06-04T08:00:00Z | 2022-06-04T08:00:00Z | false |
      | ddA_5 | locDelivered | tourDelivered | tvDelivered | 2022-06-05T08:00:00Z | 2022-06-05T08:00:00Z | false |
      | ddA_6 | locDelivered | tourDelivered | tvDelivered | 2022-06-06T08:00:00Z | 2022-06-06T08:00:00Z | false |
      | ddA_7 | locDelivered | tourDelivered | tvDelivered | 2022-06-07T08:00:00Z | 2022-06-07T08:00:00Z | false |
      | ddA_8 | locDelivered | tourDelivered | tvDelivered | 2022-06-08T08:00:00Z | 2022-06-08T08:00:00Z | false |
      | ddA_9 | locDelivered | tourDelivered | tvDelivered | 2022-06-09T08:00:00Z | 2022-06-09T08:00:00Z | false |
      | ddA_10 | locDelivered | tourDelivered | tvDelivered | 2022-06-10T08:00:00Z | 2022-06-10T08:00:00Z | false |
      | ddA_11 | locDelivered | tourDelivered | tvDelivered | 2022-06-11T08:00:00Z | 2022-06-11T08:00:00Z | false |
      | ddA_12 | locDelivered | tourDelivered | tvDelivered | 2022-06-12T08:00:00Z | 2022-06-12T08:00:00Z | false |
      | ddA_13 | locDelivered | tourDelivered | tvDelivered | 2022-06-13T08:00:00Z | 2022-06-13T08:00:00Z | false |
      | ddA_14 | locDelivered | tourDelivered | tvDelivered | 2022-06-14T08:00:00Z | 2022-06-14T08:00:00Z | false |
      | ddA_15 | locDelivered | tourDelivered | tvDelivered | 2022-06-15T08:00:00Z | 2022-06-15T08:00:00Z | false |
      | ddA_16 | locDelivered | tourDelivered | tvDelivered | 2022-06-16T08:00:00Z | 2022-06-16T08:00:00Z | false |
      | ddA_17 | locDelivered | tourDelivered | tvDelivered | 2022-06-17T08:00:00Z | 2022-06-17T08:00:00Z | false |
      | ddA_18 | locDelivered | tourDelivered | tvDelivered | 2022-06-18T08:00:00Z | 2022-06-18T08:00:00Z | false |
      | ddA_19 | locDelivered | tourDelivered | tvDelivered | 2022-06-19T08:00:00Z | 2022-06-19T08:00:00Z | false |
      | ddA_20 | locDelivered | tourDelivered | tvDelivered | 2022-06-20T08:00:00Z | 2022-06-20T08:00:00Z | false |
      | ddB_2 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-02T08:00:00Z | 2022-06-02T08:00:00Z | false |
      | ddB_3 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-03T08:00:00Z | 2022-06-03T08:00:00Z | false |
      | ddB_4 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-04T08:00:00Z | 2022-06-04T08:00:00Z | false |
      | ddB_5 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-05T08:00:00Z | 2022-06-05T08:00:00Z | false |
      | ddB_6 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-06T08:00:00Z | 2022-06-06T08:00:00Z | false |
      | ddB_7 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-07T08:00:00Z | 2022-06-07T08:00:00Z | false |
      | ddB_8 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-08T08:00:00Z | 2022-06-08T08:00:00Z | false |
      | ddB_9 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-09T08:00:00Z | 2022-06-09T08:00:00Z | false |
      | ddB_10 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-10T08:00:00Z | 2022-06-10T08:00:00Z | false |
      | ddB_11 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-11T08:00:00Z | 2022-06-11T08:00:00Z | false |
      | ddB_12 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-12T08:00:00Z | 2022-06-12T08:00:00Z | false |
      | ddB_13 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-13T08:00:00Z | 2022-06-13T08:00:00Z | false |
      | ddB_14 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-14T08:00:00Z | 2022-06-14T08:00:00Z | false |
      | ddB_15 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-15T08:00:00Z | 2022-06-15T08:00:00Z | false |
      | ddB_16 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-16T08:00:00Z | 2022-06-16T08:00:00Z | false |
      | ddB_17 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-17T08:00:00Z | 2022-06-17T08:00:00Z | false |
      | ddB_18 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-18T08:00:00Z | 2022-06-18T08:00:00Z | false |
      | ddB_19 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-19T08:00:00Z | 2022-06-19T08:00:00Z | false |
      | ddB_20 | locDelivered2 | tourDelivered | tvDelivered | 2022-06-20T08:00:00Z | 2022-06-20T08:00:00Z | false |
      | ddF_2 | locFetched | tourFetched | tvFetched | 2022-06-02T08:00:00Z | 2022-06-02T08:00:00Z | true |
      | ddF_3 | locFetched | tourFetched | tvFetched | 2022-06-03T08:00:00Z | 2022-06-03T08:00:00Z | true |
      | ddF_4 | locFetched | tourFetched | tvFetched | 2022-06-04T08:00:00Z | 2022-06-04T08:00:00Z | true |
      | ddF_5 | locFetched | tourFetched | tvFetched | 2022-06-05T08:00:00Z | 2022-06-05T08:00:00Z | true |
      | ddF_6 | locFetched | tourFetched | tvFetched | 2022-06-06T08:00:00Z | 2022-06-06T08:00:00Z | true |
      | ddF_7 | locFetched | tourFetched | tvFetched | 2022-06-07T08:00:00Z | 2022-06-07T08:00:00Z | true |
      | ddF_8 | locFetched | tourFetched | tvFetched | 2022-06-08T08:00:00Z | 2022-06-08T08:00:00Z | true |
      | ddF_9 | locFetched | tourFetched | tvFetched | 2022-06-09T08:00:00Z | 2022-06-09T08:00:00Z | true |
      | ddF_10 | locFetched | tourFetched | tvFetched | 2022-06-10T08:00:00Z | 2022-06-10T08:00:00Z | true |
      | ddF_11 | locFetched | tourFetched | tvFetched | 2022-06-11T08:00:00Z | 2022-06-11T08:00:00Z | true |
      | ddF_12 | locFetched | tourFetched | tvFetched | 2022-06-12T08:00:00Z | 2022-06-12T08:00:00Z | true |
      | ddF_13 | locFetched | tourFetched | tvFetched | 2022-06-13T08:00:00Z | 2022-06-13T08:00:00Z | true |
      | ddF_14 | locFetched | tourFetched | tvFetched | 2022-06-14T08:00:00Z | 2022-06-14T08:00:00Z | true |
      | ddF_15 | locFetched | tourFetched | tvFetched | 2022-06-15T08:00:00Z | 2022-06-15T08:00:00Z | true |
      | ddF_16 | locFetched | tourFetched | tvFetched | 2022-06-16T08:00:00Z | 2022-06-16T08:00:00Z | true |
      | ddF_17 | locFetched | tourFetched | tvFetched | 2022-06-17T08:00:00Z | 2022-06-17T08:00:00Z | true |
      | ddF_18 | locFetched | tourFetched | tvFetched | 2022-06-18T08:00:00Z | 2022-06-18T08:00:00Z | true |
      | ddF_19 | locFetched | tourFetched | tvFetched | 2022-06-19T08:00:00Z | 2022-06-19T08:00:00Z | true |
      | ddF_20 | locFetched | tourFetched | tvFetched | 2022-06-20T08:00:00Z | 2022-06-20T08:00:00Z | true |


  @from:cucumber
  Scenario: Tour and preparation date survive a delivery date change and line entry (reference replay)
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-08T21:59:59Z | ps | locDelivered |
    And update order
      | C_Order_ID | M_Tour_ID |
      | o | tourDelivered |
    And update order
      | C_Order_ID | DatePromised |
      | o | 2022-06-15T21:59:59Z |
    And validate the created orders
      | Identifier | M_Tour_ID |
      | o | tourDelivered |
    And update order
      | C_Order_ID | M_Tour_ID |
      | o | tourDelivered |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p0 | 10 |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-14 |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol2 | o | p0 | 10 |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-14 |

  @from:cucumber
  Scenario: Tour is kept when lines are entered
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-15T21:59:59Z | ps | locDelivered |
    And update order
      | C_Order_ID | M_Tour_ID |
      | o | tourDelivered |
    And validate the created orders
      | Identifier | M_Tour_ID |
      | o | tourDelivered |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p0 | 10 |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-14 |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol2 | o | p0 | 10 |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-14 |

  @from:cucumber
  Scenario: Hand-entered preparation date is kept when a line is entered
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-15T21:59:59Z | ps | locDelivered |
    And update order
      | C_Order_ID | M_Tour_ID |
      | o | tourDelivered |
    And update order
      | C_Order_ID | PreparationDate |
      | o | 2022-06-15T21:59:59Z |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-15 |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p0 | 10 |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-15 |

  @from:cucumber
  Scenario: Tour and preparation date are kept when a line product changes or the line is deleted
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-15T21:59:59Z | ps | locDelivered |
    And update order
      | C_Order_ID | M_Tour_ID |
      | o | tourDelivered |
    And validate the created orders
      | Identifier | M_Tour_ID |
      | o | tourDelivered |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p0 | 10 |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-14 |
    And update C_OrderLine:
      | C_OrderLine_ID.Identifier | M_Product_ID |
      | ol1 | p0b |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-14 |
    And delete C_OrderLine identified by ol1, but keep its id into identifierIds table
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourDelivered | 2022-06-14 |

  @from:cucumber
  Scenario: Tour of a fetched location is derived from the plan and cleared when the date has no delivery day
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-08T21:59:59Z | ps | locFetched |
    And validate the created orders
      | Identifier | M_Tour_ID |
      | o | tourFetched |
    And update order
      | C_Order_ID | DatePromised |
      | o | 2022-06-01T21:59:59Z |
    And validate the created orders
      | Identifier | M_Tour_ID |
      | o | null |

  @from:cucumber
  Scenario: Tour is cleared when the location changes to one without the tour
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-08T21:59:59Z | ps | locDelivered |
    And update order
      | C_Order_ID | M_Tour_ID |
      | o | tourDelivered |
    And validate the created orders
      | Identifier | M_Tour_ID |
      | o | tourDelivered |
    And update order
      | C_Order_ID | C_BPartner_Location_ID |
      | o | locDelivered2 |
    And validate the created orders
      | Identifier | M_Tour_ID |
      | o | null |

  @from:cucumber
  Scenario: Preparation date follows product delivery time when lines change
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-15T21:59:59Z | ps | locDelivered |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p5 | 10 |
    And validate the created orders
      | Identifier | PreparationDate |
      | o | 2022-06-09 |
    And update C_OrderLine:
      | C_OrderLine_ID.Identifier | M_Product_ID |
      | ol1 | p0 |
    And validate the created orders
      | Identifier | PreparationDate |
      | o | 2022-06-14 |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol2 | o | p5 | 10 |
    And delete C_OrderLine identified by ol2, but keep its id into identifierIds table
    And validate the created orders
      | Identifier | PreparationDate |
      | o | 2022-06-14 |

  @from:cucumber
  Scenario: Fetched location gets tour and preparation date from the plan
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-08T21:59:59Z | ps | locFetched |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p0 | 10 |
    And validate the created orders
      | Identifier | M_Tour_ID | PreparationDate |
      | o | tourFetched | 2022-06-07 |

  @from:cucumber
  Scenario: Preparation date is filled on line entry when the UI fallback is off
    Given temporarily set sys config String value 'N' for sys config 'de.metas.tourplanning.api.impl.OrderDeliveryDay.Fallback_PreparationDate'
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-15T21:59:59Z | ps | locDelivered |
    And update order
      | C_Order_ID | PreparationDate | AsUIAction |
      | o | null | Y |
    And validate the created orders
      | Identifier | PreparationDate |
      | o | null |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p0 | 10 |
    And validate the created orders
      | Identifier | PreparationDate |
      | o | 2022-06-14 |

  @from:cucumber
  Scenario: Purchase-candidate style preparation date is kept when a line is entered
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | M_PricingSystem_ID | C_BPartner_Location_ID |
      | o | N | vendorPO | 2022-06-01 | 2022-06-15T21:59:59Z | ps | locDelivered |
    And update order
      | C_Order_ID | PreparationDate |
      | o | 2022-06-12T21:59:59Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | ol1 | o | p0 | 10 |
    And validate the created orders
      | Identifier | PreparationDate |
      | o | 2022-06-12 |
