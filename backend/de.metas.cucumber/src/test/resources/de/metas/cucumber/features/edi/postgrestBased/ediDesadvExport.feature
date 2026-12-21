@from:cucumber
@allure.label.epic:E0292_EDI
@allure.label.feature:F00350_EDI
@F00350
@ghActions:run_on_executor5
Feature: EDI DESADV export via postgREST
## F00350: EDI

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2025-05-15T16:30:17+02:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And documents are accounted immediately

    And metasfresh contains M_PricingSystems
      | Identifier    |
      | pricingSystem |

    And metasfresh contains M_PriceLists
      | Identifier     | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx |
      | salesPriceList | pricingSystem      | DE           | EUR           | true  |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | salesPLV   | salesPriceList |
    And metasfresh contains C_BPartners without locations:
      | Identifier | Value               | Name               | IsCustomer | IsVendor | M_PricingSystem_ID |
      | customer1  | desadvReceiverValue | desadvReceiverName | Y          | N        | pricingSystem      |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                    |
      | customer1     | true                 | 1234567890            | edi_setting_postgrest_cust1_1 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier          | C_BPartner_ID | IsShipToDefault | IsBillToDefault | GLN           |
      | bpartner_location_1 | customer1     | Y               | Y               | 1234567890123 |


  @Id:S0468_010
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00350_EDI
  @F00350
  Scenario: create a shipment and export it to JSON

    Given metasfresh contains M_Products:
      | Identifier        | Value                       | Name                       | Description                       | GTIN        |
      | product_S0468_010 | postgRESTExportProductValue | postgRESTExportProductName | postgRESTExportProductDescription | productGTIN |

    And metasfresh contains M_Product_ASI_Data:
      | Identifier     | M_Product_ID      | C_BPartner_ID | SeqNo | GTIN          |
      | asiData_010    | product_S0468_010 | customer1     | 10    | 0575095404663 |
    And metasfresh contains M_HU_PackingMaterial:
      | M_HU_PackingMaterial_ID | M_Product_ID      | Name                |
      | pm_1_S0468_010          | product_S0468_010 | packingMaterialTest |
    And load M_HU_PackagingCode:
      | M_HU_PackagingCode_ID       | PackagingCode | HU_UnitType |
      | huPackagingCode_1_S0468_010 | ISO1          | LU          |
      | huPackagingCode_2_S0468_010 | CART          | TU          |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID                   |
      | huPackingLU_S0468_010        |
      | huPackingTU_S0468_010        |
      | huPackingVirtualPI_S0468_010 |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID         | M_HU_PI_ID                   | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID       |
      | packingVersionLU_S0468_010 | huPackingLU_S0468_010        | LU          | Y         |                             |
      | packingVersionTU_S0468_010 | huPackingTU_S0468_010        | TU          | Y         | huPackagingCode_2_S0468_010 |
      | packingVersionCU_S0468_010 | huPackingVirtualPI_S0468_010 | V           | Y         |                             |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID         | Qty | ItemType | Included_HU_PI_ID     | M_HU_PackingMaterial_ID |
      | huPiItemLU_S0468_010       | packingVersionLU_S0468_010 | 10  | HU       | huPackingTU_S0468_010 |                         |
      | huPiItemTU_S0468_010       | packingVersionTU_S0468_010 | 0   | PM       |                       | pm_1_S0468_010          |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID    | M_HU_PI_Item_ID      | M_Product_ID      | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huAuditProductTU_S0468_010 | huPiItemTU_S0468_010 | product_S0468_010 | 10  | 2025-01-01 | huPackagingCode_1_S0468_010       | gtinPiItemProduct                |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID      | PriceStd | C_UOM_ID |
      | salesPLV               | product_S0468_010 | 5.00     | PCE      |

    # C_Order.DatePromised has type "timestamp with timezone", The DB runs on timezone UTC. 
    # When I set it to 2025-04-18, it would end up as 2025-04-17 22:00 in the DB, because DataTableRow converts it from the current JVM's timezone.
    # Therefore I set it to 2025-04-18Z, to indicate that this already is in UTC and therefore not to be converted
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | OPT.POReference |
      | o_1        | true    | customer1     | 2025-04-17  | 2025-04-18Z  | testReference   |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID      | QtyEntered | OPT.M_HU_PI_Item_Product_ID.Identifier | OPT.ExternalSeqNo |
      | ol_1       | o_1                   | product_S0468_010 | 100        | huAuditProductTU_S0468_010             | 1000              |

    And the order identified by o_1 is completed
    And store order-values in TestContext
      | C_Order_ID | Column     | REST.Context   |
      | o_1        | DocumentNo | o_1_DocumentNo |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | s_s_1      | ol_1                      | N             | 100          |
       
    # This controls the SSCC18 value such that our LU and desc-pack get SSCC18-value 012345670010000005
    And setup the SSCC18 code generator with GS1ManufacturerCode 1234567, GS1ExtensionDigit 0 and next sequence number always=1000000.

    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | s_s_1                            | D            | true                | false       |

    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID | REST.Context.DocumentNo       |
      | s_s_1                            | s_1                   | shipment_S0468_010_ID   | shipment_S0468_010_DocumentNo |

    # cleanup; otherwise, all HUs with an SSCC18 will have the same SSCC18-value for the remainder of this test-run
    And reset the SSCC18 code generator's next sequence number back to its actual sequence.

    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | d_1                      | customer1                | o_1                   | P                | d_1          |

    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{  
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_S0468_010_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[{
  "metasfresh_DESADV": {
    "Parties": {
      "Buyer": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "Invoicee": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "Supplier": {
        "Name": "metasfresh AG",
        "Name2": null,
        "Value": "metasfresh"
      },
      "DeliveryParty": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "Buyer_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      },
      "Invoicee_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      },
      "Supplier_Location": {
        "GLN": null,
        "City": "Bonn",
        "Postal": "53179",
        "Address1": "Am Nossbacher Weg 2",
        "Address2": null,
        "CountryCode": "DE"
      },
      "UltimateConsignee": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "DeliveryParty_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      },
      "UltimateConsignee_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      }
    },
    "Version": "0.3",
    "Currency": {
      "ISO_Code": "EUR",
      "CurSymbol": "€"
    },
    "Packings": [
      {
        "SeqNo": 1,
        "LineItems": [
          {
            "Line": 10,
            "QtyTU": 10,
            "LotNumber": null,
            "DesadvLine": {
              "Product": {
                "Name": "postgRESTExportProductName",
                "GTIN_CU": "0575095404663",
                "GTIN_TU": null,
                "NetWeight": 0,
                "Description": "postgRESTExportProductDescription",
                "GrossWeight": null,
                "BuyerProductNo": null,
                "GrossWeightUOM": {},
                "SupplierProductNo": "postgRESTExportProductValue"
              },
              "Order_Line": 10,
              "ORDERS_Line": 1000,
              "DesadvLine": 10,
              "InvoicingUOM": {
                "Name": "Stück",
                "X12DE355": "PCE"
              },
              "ShipmentLine": 10,
              "DesadvLineUOM": {
                "Name": "Stück",
                "X12DE355": "PCE"
              },
              "OrderDocumentNo": "@o_1_DocumentNo@",
              "Order_POReference": "testReference",
              "Order_IsPOReferenceBuyerOrderNo": false,
              "QtyOrderedInDesadvLineUOM": 100,
              "QtyDeliveredInInvoicingUOM": 100,
              "QtyDeliveredInDesadvLineUOM": 100,
              "LineItemLine": 10,
              "IsDeliveryClosed": true
            },
            "QtyCUsPerLU": 100,
            "QtyCUsPerTU": 10,
            "BestBeforeDate": null,
            "GTIN_TU_PackingMaterial": "0575095404663",
            "QtyCUsPerLU_InInvoiceUOM": 100,
            "QtyCUsPerTU_InInvoiceUOM": 10,
            "M_HU_PackagingCode_TU_Text": "CART",
            "IsSubArticle": false,
            "MainArticleLine": null
          }
        ],
        "IPA_SSCC18": "012345670010000005",
        "GTIN_PackingMaterial": "gtinPiItemProduct",
        "M_HU_PackagingCode_Text": "ISO1"
      }
    ],
    "M_InOut_ID": @shipment_S0468_010_ID@,
    "DateOrdered": "2025-04-17T00:00:00",
    "Order_POReference": "testReference",
    "Order_IsPOReferenceBuyerOrderNo": false,
    "DatePromised": "2025-04-18T00:00:00+00:00",
    "MovementDate": "2025-04-18T00:00:00",
    "EDI_Desadv_ID": @d_1@,
    "DeliveryViaRule": "P",
    "ShipmentDocumentNo": "@shipment_S0468_010_DocumentNo@",
    "InvoicableQtyBasedOn": "Nominal",
    "TechnicalRecipientGLN": "1234567890",
    "DesadvLineWithNoPacking": []
  }
}]
    """

#   no need to wait. the process runs synchronously
    And after not more than 1s, M_InOut records have the following export status
      | M_InOut_ID | EDI_ExportStatus |
      | s_1        | S                |

  @Id:S0468_020
  @from:cucumber
  Scenario: DESADV export merges compensation group sub-articles into main article pack

    # Three products: main article (Mischkarton) and two sub-articles
    Given metasfresh contains M_Products:
      | Identifier    | Value                     | Name                     |
      | mainProduct   | compGroupMainProductValue | Mischkarton 4000g        |
      | subProduct1   | compGroupSubProduct1Value | Tofu geräuchert 200g     |
      | subProduct2   | compGroupSubProduct2Value | Tofu Natur 300g          |

    And metasfresh contains M_Product_ASI_Data:
      | Identifier    | M_Product_ID | C_BPartner_ID | SeqNo | GTIN              |
      | asiData_main  | mainProduct  | customer1     | 10    | mainProductGTIN   |
      | asiData_sub1  | subProduct1  | customer1     | 10    | subProduct1GTIN   |
      | asiData_sub2  | subProduct2  | customer1     | 10    | subProduct2GTIN   |
    And metasfresh contains M_HU_PackingMaterial:
      | M_HU_PackingMaterial_ID | M_Product_ID | Name            |
      | pm_main                 | mainProduct  | pmMainProduct   |
      | pm_sub1                 | subProduct1  | pmSubProduct1   |
      | pm_sub2                 | subProduct2  | pmSubProduct2   |
    And load M_HU_PackagingCode:
      | M_HU_PackagingCode_ID | PackagingCode | HU_UnitType |
      | huPkgCodeLU           | ISO1          | LU          |
      | huPkgCodeTU           | CART          | TU          |

    # HU PI setup for main product
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID        |
      | huPILU_main       |
      | huPITU_main       |
      | huPIVirtual_main  |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID       | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID |
      | huPIVerLU_main     | huPILU_main      | LU          | Y         |                       |
      | huPIVerTU_main     | huPITU_main      | TU          | Y         | huPkgCodeTU           |
      | huPIVerCU_main     | huPIVirtual_main | V           | Y         |                       |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID | M_HU_PackingMaterial_ID |
      | huPiItemLU_main            | huPIVerLU_main     | 10  | HU       | huPITU_main       |                         |
      | huPiItemTU_main            | huPIVerTU_main     | 0   | PM       |                    | pm_main                 |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID  | M_Product_ID | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huPiProd_main           | huPiItemTU_main  | mainProduct  | 10  | 2025-01-01 | huPkgCodeLU                       | mainLuGTIN                       |

    # HU PI setup for sub-product 1
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID        |
      | huPILU_sub1       |
      | huPITU_sub1       |
      | huPIVirtual_sub1  |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID        | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID |
      | huPIVerLU_sub1     | huPILU_sub1       | LU          | Y         |                       |
      | huPIVerTU_sub1     | huPITU_sub1       | TU          | Y         | huPkgCodeTU           |
      | huPIVerCU_sub1     | huPIVirtual_sub1  | V           | Y         |                       |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID | M_HU_PackingMaterial_ID |
      | huPiItemLU_sub1            | huPIVerLU_sub1     | 10  | HU       | huPITU_sub1       |                         |
      | huPiItemTU_sub1            | huPIVerTU_sub1     | 0   | PM       |                    | pm_sub1                 |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID  | M_Product_ID | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huPiProd_sub1           | huPiItemTU_sub1  | subProduct1  | 10  | 2025-01-01 | huPkgCodeLU                       | sub1LuGTIN                       |

    # HU PI setup for sub-product 2
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID        |
      | huPILU_sub2       |
      | huPITU_sub2       |
      | huPIVirtual_sub2  |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID        | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID |
      | huPIVerLU_sub2     | huPILU_sub2       | LU          | Y         |                       |
      | huPIVerTU_sub2     | huPITU_sub2       | TU          | Y         | huPkgCodeTU           |
      | huPIVerCU_sub2     | huPIVirtual_sub2  | V           | Y         |                       |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID | M_HU_PackingMaterial_ID |
      | huPiItemLU_sub2            | huPIVerLU_sub2     | 10  | HU       | huPITU_sub2       |                         |
      | huPiItemTU_sub2            | huPIVerTU_sub2     | 0   | PM       |                    | pm_sub2                 |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID  | M_Product_ID | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huPiProd_sub2           | huPiItemTU_sub2  | subProduct2  | 10  | 2025-01-01 | huPkgCodeLU                       | sub2LuGTIN                       |

    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID |
      | salesPLV               | mainProduct  | 10.00    | PCE      |
      | salesPLV               | subProduct1  | 3.00     | PCE      |
      | salesPLV               | subProduct2  | 4.00     | PCE      |

    # Create order with 3 lines in one compensation group
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | OPT.POReference    |
      | o_cg       | true    | customer1     | 2025-04-17  | 2025-04-18Z  | compGroupReference |
    And metasfresh contains C_Order_CompensationGroups:
      | Identifier | C_Order_ID | Name        |
      | cg_1       | o_cg       | Mischkarton |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered | M_HU_PI_Item_Product_ID | C_Order_CompensationGroup_ID |
      | ol_main    | o_cg       | mainProduct  | 10         | huPiProd_main           | cg_1                         |
      | ol_sub1    | o_cg       | subProduct1  | 10         | huPiProd_sub1           | cg_1                         |
      | ol_sub2    | o_cg       | subProduct2  | 10         | huPiProd_sub2           | cg_1                         |

    And the order identified by o_cg is completed
    And store order-values in TestContext
      | C_Order_ID | Column     | REST.Context     |
      | o_cg       | DocumentNo | o_cg_DocumentNo  |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ss_main    | ol_main        | N             | 10           |
      | ss_sub1    | ol_sub1        | N             | 10           |
      | ss_sub2    | ol_sub2        | N             | 10           |

    And setup the SSCC18 code generator with GS1ManufacturerCode 1234567, GS1ExtensionDigit 0 and next sequence number always=1000000.

    And 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID.Identifier |
      | ss_main                          |
      | ss_sub1                          |
      | ss_sub2                          |

    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID | REST.Context.DocumentNo     |
      | ss_main                          | s_cg                  | shipment_cg_ID          | shipment_cg_DocumentNo      |

    And reset the SSCC18 code generator's next sequence number back to its actual sequence.

    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | d_cg                     | customer1                | o_cg                  | P                | d_cg         |

    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_cg       | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_cg_ID@"
    }
  ]
}
    """
    # The compensation group merging should produce 1 pack (from originally 3):
    # the main article's pack absorbs the sub-article packs.
    # Result: 1 main article LineItem (IsSubArticle=false) + 2 sub-article LineItems (IsSubArticle=true with MainArticleLine)
    Then verify DESADV JSON export has compensation group packing:
      | PackingCount | MainArticleCount | SubArticleCount | IsDeliveryClosed |
      | 1            | 1                | 2               | true             |

    And after not more than 1s, M_InOut records have the following export status
      | M_InOut_ID | EDI_ExportStatus |
      | s_cg       | S                |

  @Id:S0468_030
  @from:cucumber
  Scenario: DESADV export with multiple shipments only includes packs from the requested shipment

    # One simple product — no compensation groups needed (that's tested in S0468_020)
    Given metasfresh contains M_Products:
      | Identifier     |
      | prod_multiShip |

    And metasfresh contains M_Product_ASI_Data:
      | Identifier   | M_Product_ID   | C_BPartner_ID | SeqNo |
      | asiData_ms   | prod_multiShip | customer1     | 10    |
    And metasfresh contains M_HU_PackingMaterial:
      | M_HU_PackingMaterial_ID | M_Product_ID   | Name       |
      | pm_ms                   | prod_multiShip | pmMultiShip |
    And load M_HU_PackagingCode:
      | M_HU_PackagingCode_ID | PackagingCode | HU_UnitType |
      | huPkgCodeLU_ms        | ISO1          | LU          |
      | huPkgCodeTU_ms        | CART          | TU          |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID     |
      | huPILU_ms      |
      | huPITU_ms      |
      | huPIVirtual_ms |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID     | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID |
      | huPIVerLU_ms       | huPILU_ms      | LU          | Y         |                       |
      | huPIVerTU_ms       | huPITU_ms      | TU          | Y         | huPkgCodeTU_ms        |
      | huPIVerCU_ms       | huPIVirtual_ms | V           | Y         |                       |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID | M_HU_PackingMaterial_ID |
      | huPiItemLU_ms              | huPIVerLU_ms       | 10  | HU       | huPITU_ms         |                         |
      | huPiItemTU_ms              | huPIVerTU_ms       | 0   | PM       |                    | pm_ms                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID   | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huPiProd_ms             | huPiItemTU_ms    | prod_multiShip | 10  | 2025-01-01 | huPkgCodeLU_ms                    | msLuGTIN                         |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID   | PriceStd | C_UOM_ID |
      | salesPLV               | prod_multiShip | 5.00     | PCE      |

    # Order 1 — POReference "multiShipRef"
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | POReference  |
      | o_ms_1     | true    | customer1     | 2025-04-17  | 2025-04-18Z  | multiShipRef |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID   | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_ms_1    | o_ms_1     | prod_multiShip | 10         | huPiProd_ms             |
    And the order identified by o_ms_1 is completed

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ss_ms_1    | ol_ms_1        | N             | 10           |

    And setup the SSCC18 code generator with GS1ManufacturerCode 1234567, GS1ExtensionDigit 0 and next sequence number always=1000000.

    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_ms_1                          | D            | true                | false       |

    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID | REST.Context.DocumentNo |
      | ss_ms_1                          | s_ms_1                | shipment_ms1_ID         | shipment_ms1_DocNo      |

    And reset the SSCC18 code generator's next sequence number back to its actual sequence.

    # Order 2 — same BPartner, same POReference → reuses the same DESADV
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | POReference  |
      | o_ms_2     | true    | customer1     | 2025-04-17  | 2025-04-18Z  | multiShipRef |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID   | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_ms_2    | o_ms_2     | prod_multiShip | 10         | huPiProd_ms             |
    And the order identified by o_ms_2 is completed

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ss_ms_2    | ol_ms_2        | N             | 10           |

    And setup the SSCC18 code generator with GS1ManufacturerCode 1234567, GS1ExtensionDigit 0 and next sequence number always=2000000.

    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_ms_2                          | D            | true                | false       |

    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID | REST.Context.DocumentNo |
      | ss_ms_2                          | s_ms_2                | shipment_ms2_ID         | shipment_ms2_DocNo      |

    And reset the SSCC18 code generator's next sequence number back to its actual sequence.

    # Verify both shipments share the same DESADV (test precondition)
    Then M_InOut records share the same EDI_Desadv:
      | M_InOut_ID |
      | s_ms_1     |
      | s_ms_2     |

    # Export shipment 1 and verify it has exactly 1 pack (not 2)
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_ms_1     | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ms1_ID@"
    }
  ]
}
    """
    Then verify DESADV JSON export has compensation group packing:
      | PackingCount | MainArticleCount | SubArticleCount | IsDeliveryClosed |
      | 1            | 1                | 0               | true             |

    # Export shipment 2 and verify it also has exactly 1 pack (not 2)
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ms2_ID@"
    }
  ]
}
    """
    Then verify DESADV JSON export has compensation group packing:
      | PackingCount | MainArticleCount | SubArticleCount | IsDeliveryClosed |
      | 1            | 1                | 0               | true             |

  @Id:S0468_040
  @from:cucumber
  Scenario: DESADV export includes unshipped order lines in DesadvLineWithNoPacking

    # Two products: one will be shipped, one will NOT be shipped at all
    Given metasfresh contains M_Products:
      | Identifier      |
      | prod_shipped    |
      | prod_notShipped |
      | prod_noSeqNo    |

    And metasfresh contains M_Product_ASI_Data:
      | Identifier      | M_Product_ID    | C_BPartner_ID | SeqNo |
      | asiData_shipped | prod_shipped    | customer1     | 10    |
      | asiData_notShip | prod_notShipped | customer1     | 10    |
      | asiData_noSeqNo | prod_noSeqNo    | customer1     | 10    |
    And metasfresh contains M_HU_PackingMaterial:
      | M_HU_PackingMaterial_ID | M_Product_ID | Name        |
      | pm_shipped              | prod_shipped | pmShipped   |
    And load M_HU_PackagingCode:
      | M_HU_PackagingCode_ID | PackagingCode | HU_UnitType |
      | huPkgCodeLU_ns        | ISO1          | LU          |
      | huPkgCodeTU_ns        | CART          | TU          |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID     |
      | huPILU_ns      |
      | huPITU_ns      |
      | huPIVirtual_ns |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID     | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID |
      | huPIVerLU_ns       | huPILU_ns      | LU          | Y         |                       |
      | huPIVerTU_ns       | huPITU_ns      | TU          | Y         | huPkgCodeTU_ns        |
      | huPIVerCU_ns       | huPIVirtual_ns | V           | Y         |                       |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID | M_HU_PackingMaterial_ID |
      | huPiItemLU_ns              | huPIVerLU_ns       | 10  | HU       | huPITU_ns         |                         |
      | huPiItemTU_ns              | huPIVerTU_ns       | 0   | PM       |                    | pm_shipped              |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huPiProd_ns             | huPiItemTU_ns    | prod_shipped | 10  | 2025-01-01 | huPkgCodeLU_ns                    | nsLuGTIN                         |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID    | PriceStd | C_UOM_ID |
      | salesPLV               | prod_shipped    | 5.00     | PCE      |
      | salesPLV               | prod_notShipped | 3.00     | PCE      |
      | salesPLV               | prod_noSeqNo    | 2.00     | PCE      |

    # Order with 2 lines
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | OPT.POReference   |
      | o_ns       | true    | customer1     | 2025-04-17  | 2025-04-18Z  | partialShipRef    |
    And metasfresh contains C_OrderLines:
      | Identifier    | C_Order_ID | M_Product_ID    | QtyEntered | OPT.M_HU_PI_Item_Product_ID | OPT.ExternalSeqNo |
      | ol_shipped    | o_ns       | prod_shipped    | 100        | huPiProd_ns                 |                   |
      | ol_notShipped | o_ns       | prod_notShipped | 50         |                             | 2000              |
      # ExternalSeqNo 0 = line number of the incoming ORDERS unknown (e.g. order candidate without a line number): exported as null
      | ol_noSeqNo    | o_ns       | prod_noSeqNo    | 30         |                             | 0                 |
    And the order identified by o_ns is completed

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier    | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ss_shipped    | ol_shipped     | N             | 100          |
      | ss_notShipped | ol_notShipped  | N             | 50           |
      | ss_noSeqNo    | ol_noSeqNo     | N             | 30           |

    And setup the SSCC18 code generator with GS1ManufacturerCode 1234567, GS1ExtensionDigit 0 and next sequence number always=1000000.

    # Only ship the first line — the second line is NOT shipped at all
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_shipped                       | D            | true                | false       |

    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID | REST.Context.DocumentNo     |
      | ss_shipped                       | s_ns                  | shipment_ns_ID          | shipment_ns_DocumentNo      |

    And reset the SSCC18 code generator's next sequence number back to its actual sequence.

    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | d_ns                     | customer1                | o_ns                  | P                | d_ns         |

    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_ns       | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ns_ID@"
    }
  ]
}
    """
    # The shipped line should be in Packings, the unshipped line should be in DesadvLineWithNoPacking
    Then verify DESADV JSON export has compensation group packing:
      | PackingCount | MainArticleCount | SubArticleCount | IsDeliveryClosed |
      | 1            | 1                | 0               | true             |

    And verify DESADV JSON export has DesadvLineWithNoPacking:
      | Order_Line | ORDERS_Line | QtyOrderedInDesadvLineUOM | QtyDeliveredInDesadvLineUOM | IsDeliveryClosed | QtyCUsPerTU |
      | 20         | 2000        | 50                        | 0                           | false            | 0           |
      | 30         |             | 30                        | 0                           | false            | 0           |

  @Id:S0468_050
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00350_EDI
  Scenario: DESADV export uses M_Product_ASI_Data.EAN13_ProductCode as GTIN_CU fallback when GTIN is empty

    # Product has NO GTIN (column intentionally omitted so p.gtin = NULL)
    # ASI data has EAN13_ProductCode but NO GTIN (so asi_data.gtin = NULL)
    # Migration 5802510 widened M_Product_ASI_Data.EAN13_ProductCode from VARCHAR(4)
    # to VARCHAR(50), so it can now hold a real 13-digit EAN. The COALESCE resolution:
    # COALESCE(dl.gtin_cu=NULL, asi_data.gtin=NULL, asi_data.ean13_productcode='4012345001234', p.gtin=NULL) → '4012345001234'
    Given metasfresh contains M_Products:
      | Identifier         | Value                          | Name                          | Description                          |
      | product_S0468_050  | ean13FallbackProductValue      | ean13FallbackProductName      | ean13FallbackProductDescription      |

    And metasfresh contains M_Product_ASI_Data:
      | Identifier      | M_Product_ID      | C_BPartner_ID | SeqNo | EAN13_ProductCode |
      | asiData_050     | product_S0468_050 | customer1     | 10    | 4012345001234     |
    And metasfresh contains M_HU_PackingMaterial:
      | M_HU_PackingMaterial_ID | M_Product_ID      | Name                     |
      | pm_1_S0468_050          | product_S0468_050 | packingMaterialEan13Test |
    And load M_HU_PackagingCode:
      | M_HU_PackagingCode_ID       | PackagingCode | HU_UnitType |
      | huPackagingCode_1_S0468_050 | ISO1          | LU          |
      | huPackagingCode_2_S0468_050 | CART          | TU          |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID                   |
      | huPackingLU_S0468_050        |
      | huPackingTU_S0468_050        |
      | huPackingVirtualPI_S0468_050 |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID         | M_HU_PI_ID                   | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID       |
      | packingVersionLU_S0468_050 | huPackingLU_S0468_050        | LU          | Y         |                             |
      | packingVersionTU_S0468_050 | huPackingTU_S0468_050        | TU          | Y         | huPackagingCode_2_S0468_050 |
      | packingVersionCU_S0468_050 | huPackingVirtualPI_S0468_050 | V           | Y         |                             |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID         | Qty | ItemType | Included_HU_PI_ID     | M_HU_PackingMaterial_ID |
      | huPiItemLU_S0468_050       | packingVersionLU_S0468_050 | 10  | HU       | huPackingTU_S0468_050 |                         |
      | huPiItemTU_S0468_050       | packingVersionTU_S0468_050 | 0   | PM       |                       | pm_1_S0468_050          |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID    | M_HU_PI_Item_ID      | M_Product_ID      | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huAuditProductTU_S0468_050 | huPiItemTU_S0468_050 | product_S0468_050 | 10  | 2025-01-01 | huPackagingCode_1_S0468_050       | gtinPiItemProductEan13           |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID      | PriceStd | C_UOM_ID |
      | salesPLV               | product_S0468_050 | 5.00     | PCE      |

    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | OPT.POReference    |
      | o_050      | true    | customer1     | 2025-04-17  | 2025-04-18Z  | ean13FallbackRef   |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID      | QtyEntered | OPT.M_HU_PI_Item_Product_ID.Identifier | OPT.ExternalSeqNo |
      | ol_050     | o_050      | product_S0468_050 | 100        | huAuditProductTU_S0468_050             | 0                 |

    And the order identified by o_050 is completed
    And store order-values in TestContext
      | C_Order_ID | Column     | REST.Context      |
      | o_050      | DocumentNo | o_050_DocumentNo  |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | s_s_050    | ol_050                    | N             | 100          |

    And setup the SSCC18 code generator with GS1ManufacturerCode 1234567, GS1ExtensionDigit 0 and next sequence number always=1000000.

    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | s_s_050                          | D            | true                | false       |

    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID | REST.Context.DocumentNo       |
      | s_s_050                          | s_050                 | shipment_S0468_050_ID   | shipment_S0468_050_DocumentNo |

    And reset the SSCC18 code generator's next sequence number back to its actual sequence.

    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | d_050                    | customer1                | o_050                 | P                | d_050        |

    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_050      | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_S0468_050_ID@"
    }
  ]
}
    """
    # Assert that GTIN_CU is resolved from EAN13_ProductCode (the COALESCE fallback) because:
    #   - EDI_DesadvLine.GTIN_CU is NULL (no GTIN set on the desadv line)
    #   - M_Product_ASI_Data.GTIN is NULL (not provided in fixture)
    #   - M_Product_ASI_Data.EAN13_ProductCode = '4012345001234'  ← this wins
    #   - M_Product.GTIN is NULL (not provided in fixture)
    Then the metasfresh REST-API responds with
    """
[{
  "metasfresh_DESADV": {
    "Parties": {
      "Buyer": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "Invoicee": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "Supplier": {
        "Name": "metasfresh AG",
        "Name2": null,
        "Value": "metasfresh"
      },
      "DeliveryParty": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "Buyer_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      },
      "Invoicee_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      },
      "Supplier_Location": {
        "GLN": null,
        "City": "Bonn",
        "Postal": "53179",
        "Address1": "Am Nossbacher Weg 2",
        "Address2": null,
        "CountryCode": "DE"
      },
      "UltimateConsignee": {
        "Name": "desadvReceiverName",
        "Name2": null,
        "Value": "desadvReceiverValue"
      },
      "DeliveryParty_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      },
      "UltimateConsignee_Location": {
        "GLN": "1234567890123",
        "City": null,
        "Postal": null,
        "Address1": null,
        "Address2": null,
        "CountryCode": "DE"
      }
    },
    "Version": "0.3",
    "Currency": {
      "ISO_Code": "EUR",
      "CurSymbol": "€"
    },
    "Packings": [
      {
        "SeqNo": 1,
        "LineItems": [
          {
            "Line": 10,
            "QtyTU": 10,
            "LotNumber": null,
            "DesadvLine": {
              "Product": {
                "Name": "ean13FallbackProductName",
                "GTIN_CU": "4012345001234",
                "GTIN_TU": null,
                "NetWeight": 0,
                "Description": "ean13FallbackProductDescription",
                "GrossWeight": null,
                "BuyerProductNo": null,
                "GrossWeightUOM": {},
                "SupplierProductNo": "ean13FallbackProductValue"
              },
              "Order_Line": 10,
              "ORDERS_Line": null,
              "DesadvLine": 10,
              "InvoicingUOM": {
                "Name": "Stück",
                "X12DE355": "PCE"
              },
              "ShipmentLine": 10,
              "DesadvLineUOM": {
                "Name": "Stück",
                "X12DE355": "PCE"
              },
              "OrderDocumentNo": "@o_050_DocumentNo@",
              "Order_POReference": "ean13FallbackRef",
              "QtyOrderedInDesadvLineUOM": 100,
              "QtyDeliveredInInvoicingUOM": 100,
              "QtyDeliveredInDesadvLineUOM": 100,
              "IsDeliveryClosed": true
            },
            "QtyCUsPerLU": 100,
            "QtyCUsPerTU": 10,
            "BestBeforeDate": null,
            "GTIN_TU_PackingMaterial": null,
            "QtyCUsPerLU_InInvoiceUOM": 100,
            "QtyCUsPerTU_InInvoiceUOM": 10,
            "M_HU_PackagingCode_TU_Text": "CART",
            "IsSubArticle": false,
            "MainArticleLine": null
          }
        ],
        "IPA_SSCC18": "012345670010000005",
        "GTIN_PackingMaterial": "gtinPiItemProductEan13",
        "M_HU_PackagingCode_Text": "ISO1"
      }
    ],
    "M_InOut_ID": @shipment_S0468_050_ID@,
    "DateOrdered": "2025-04-17T00:00:00",
    "Order_POReference": "ean13FallbackRef",
    "Order_IsPOReferenceBuyerOrderNo": false,
    "DatePromised": "2025-04-18T00:00:00+00:00",
    "MovementDate": "2025-04-18T00:00:00",
    "EDI_Desadv_ID": @d_050@,
    "DeliveryViaRule": "P",
    "ShipmentDocumentNo": "@shipment_S0468_050_DocumentNo@",
    "InvoicableQtyBasedOn": "Nominal",
    "TechnicalRecipientGLN": "1234567890",
    "DesadvLineWithNoPacking": []
  }
}]
    """

    And after not more than 1s, M_InOut records have the following export status
      | M_InOut_ID | EDI_ExportStatus |
      | s_050      | S                |

  @Id:S0468_060
  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00350_EDI
  Scenario: DESADV export uses M_Product_ASI_Data.EAN_CU as GTIN_CU fallback when GTIN and EAN13_ProductCode are empty

    # Product has NO GTIN (column intentionally omitted so p.gtin = NULL)
    # M_Product_ASI_Data row carries EAN_CU only (no GTIN, no EAN13_ProductCode).
    # The COALESCE resolution in get_desadv_packs_json_fn:
    # COALESCE(dl.gtin_cu=NULL, asi_data.gtin=NULL, asi_data.ean_cu='4012345987654', asi_data.ean13_productcode=NULL, p.gtin=NULL) → '4012345987654'
    # Without this scenario's coverage, the prior chain would skip EAN_CU and resolve GTIN_CU to NULL.
    Given metasfresh contains M_Products:
      | Identifier         | Value                          | Name                          | Description                          |
      | product_S0468_060  | ean_cuFallbackProductValue     | ean_cuFallbackProductName     | ean_cuFallbackProductDescription     |

    And metasfresh contains M_Product_ASI_Data:
      | Identifier      | M_Product_ID      | C_BPartner_ID | SeqNo | EAN_CU        |
      | asiData_060     | product_S0468_060 | customer1     | 10    | 4012345987654 |
    And metasfresh contains M_HU_PackingMaterial:
      | M_HU_PackingMaterial_ID | M_Product_ID      | Name                      |
      | pm_1_S0468_060          | product_S0468_060 | packingMaterialEanCuTest  |
    And load M_HU_PackagingCode:
      | M_HU_PackagingCode_ID       | PackagingCode | HU_UnitType |
      | huPackagingCode_1_S0468_060 | ISO1          | LU          |
      | huPackagingCode_2_S0468_060 | CART          | TU          |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID                   |
      | huPackingLU_S0468_060        |
      | huPackingTU_S0468_060        |
      | huPackingVirtualPI_S0468_060 |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID         | M_HU_PI_ID                   | HU_UnitType | IsCurrent | M_HU_PackagingCode_ID       |
      | packingVersionLU_S0468_060 | huPackingLU_S0468_060        | LU          | Y         |                             |
      | packingVersionTU_S0468_060 | huPackingTU_S0468_060        | TU          | Y         | huPackagingCode_2_S0468_060 |
      | packingVersionCU_S0468_060 | huPackingVirtualPI_S0468_060 | V           | Y         |                             |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID         | Qty | ItemType | Included_HU_PI_ID     | M_HU_PackingMaterial_ID |
      | huPiItemLU_S0468_060       | packingVersionLU_S0468_060 | 10  | HU       | huPackingTU_S0468_060 |                         |
      | huPiItemTU_S0468_060       | packingVersionTU_S0468_060 | 0   | PM       |                       | pm_1_S0468_060          |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID    | M_HU_PI_Item_ID      | M_Product_ID      | Qty | ValidFrom  | M_HU_PackagingCode_LU_Fallback_ID | GTIN_LU_PackingMaterial_Fallback |
      | huAuditProductTU_S0468_060 | huPiItemTU_S0468_060 | product_S0468_060 | 10  | 2025-01-01 | huPackagingCode_1_S0468_060       | gtinPiItemProductEanCu           |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID      | PriceStd | C_UOM_ID |
      | salesPLV               | product_S0468_060 | 5.00     | PCE      |

    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | OPT.POReference   |
      | o_060      | true    | customer1     | 2025-04-17  | 2025-04-18Z  | ean_cuFallbackRef |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID      | QtyEntered | OPT.M_HU_PI_Item_Product_ID.Identifier |
      | ol_060     | o_060      | product_S0468_060 | 100        | huAuditProductTU_S0468_060             |

    And the order identified by o_060 is completed
    And store order-values in TestContext
      | C_Order_ID | Column     | REST.Context      |
      | o_060      | DocumentNo | o_060_DocumentNo  |

    And wait until all rabbitMQ queues are empty or throw exception after 5 minutes
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | s_s_060    | ol_060                    | N             | 100          |

    And setup the SSCC18 code generator with GS1ManufacturerCode 1234567, GS1ExtensionDigit 0 and next sequence number always=1000000.

    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | s_s_060                          | D            | true                | false       |

    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID | REST.Context.DocumentNo       |
      | s_s_060                          | s_060                 | shipment_S0468_060_ID   | shipment_S0468_060_DocumentNo |

    And reset the SSCC18 code generator's next sequence number back to its actual sequence.

    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | d_060                    | customer1                | o_060                 | P                | d_060        |

    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_060      | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_S0468_060_ID@"
    }
  ]
}
    """
    # Assert that GTIN_CU is resolved from EAN_CU (the new COALESCE fallback layer) because:
    #   - EDI_DesadvLine.GTIN_CU is NULL (no GTIN set on the desadv line)
    #   - M_Product_ASI_Data.GTIN is NULL (not provided in fixture)
    #   - M_Product_ASI_Data.EAN_CU = '4012345987654'  ← this wins
    #   - M_Product_ASI_Data.EAN13_ProductCode is NULL (not provided in fixture)
    #   - M_Product.GTIN is NULL (not provided in fixture)
    Then the metasfresh REST-API responds with
    """
[{
  "metasfresh_DESADV": {
    "Packings": [
      {
        "SeqNo": 1,
        "LineItems": [
          {
            "Line": 10,
            "DesadvLine": {
              "Product": {
                "Name": "ean_cuFallbackProductName",
                "GTIN_CU": "4012345987654",
                "Description": "ean_cuFallbackProductDescription",
                "SupplierProductNo": "ean_cuFallbackProductValue"
              }
            }
          }
        ]
      }
    ],
    "M_InOut_ID": @shipment_S0468_060_ID@,
    "EDI_Desadv_ID": @d_060@
  }
}]
    """

    And after not more than 1s, M_InOut records have the following export status
      | M_InOut_ID | EDI_ExportStatus |
      | s_060      | S                |

  @Id:S29231_100
  @from:cucumber
  Scenario: S29231_100 — Two orders, one consolidated shipment → export view emits two DESADV JSONs
  ## Two EDI-configured orders, same BPartner, distinct POReferences → consolidated shipment.
  ## The PostgREST export endpoint must emit exactly 2 array elements — one per source-order
  ## DESADV — each carrying its own POReference and EDI_Desadv_ID.
  ## Uses two DISTINCT products (pA + pB) with non-trivial line counts to allow strict
  ## projection testing: DESADV A has 2 lines (pA qty 10, pB qty 5); DESADV B has 1 line
  ## (pB qty 7). The shared product pB appears in BOTH DESADVs at DIFFERENT qtys.

    Given set sys config boolean value true for sys config de.metas.report.jasper.IsMockReportService
    And metasfresh is configured for One-DESADV-Per-ORDERS
    And metasfresh initially has no EDI_Desadv_Pack_Item data
    And metasfresh initially has no EDI_Desadv_Pack data
    And destroy existing M_HUs
    And load M_Warehouse:
      | M_Warehouse_ID | Value        |
      | warehouseStd   | StdWarehouse |

    # Two distinct products so each DESADV element can be verified to contain only its own lines
    And metasfresh contains M_Products:
      | Identifier      |
      | pA_S29231_100   |
      | pB_S29231_100   |
    And metasfresh contains M_PricingSystems
      | Identifier      |
      | ps_S29231_100   |
    And metasfresh contains M_PriceLists
      | Identifier      | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx | IsTaxIncluded | PricePrecision |
      | pl_S29231_100   | ps_S29231_100      | DE           | EUR           | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier      | M_PriceList_ID  |
      | plv_S29231_100  | pl_S29231_100   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID    | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | plv_S29231_100         | pA_S29231_100   | 10.0     | PCE      | Normal           |
      | plv_S29231_100         | pB_S29231_100   | 5.0      | PCE      | Normal           |

    # BPartner: EDI DESADV recipient — the gate condition for DESADV creation at order-complete
    And metasfresh contains C_BPartners:
      | Identifier      | IsCustomer | M_PricingSystem_ID | GLN           |
      | bp_S29231_100   | Y          | ps_S29231_100      | 9900000290010 |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                  |
      | bp_S29231_100 | true                 | 9900000290010         | edi_setting_S29231_100_bp   |

    # HU packing: LU holds up to 20 TUs, each TU holds 10 PCE (for pA) or 5 PCE (for pB)
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID        |
      | pi_LU_S29231_100  |
      | pi_TU_S29231_100  |
      | pi_VHU_S29231_100 |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID  | M_HU_PI_ID        | HU_UnitType | IsCurrent |
      | piv_LU_S29231_100   | pi_LU_S29231_100  | LU          | Y         |
      | piv_TU_S29231_100   | pi_TU_S29231_100  | TU          | Y         |
      | piv_VHU_S29231_100  | pi_VHU_S29231_100 | V           | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID     | M_HU_PI_Version_ID  | Qty | ItemType | Included_HU_PI_ID  |
      | pii_LU_S29231_100   | piv_LU_S29231_100   | 20  | HU       | pi_TU_S29231_100   |
      | pii_TU_S29231_100   | piv_TU_S29231_100   | 0   | PM       |                    |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID  | M_HU_PI_Item_ID   | M_Product_ID    | Qty | ValidFrom  |
      | pipA_S29231_100          | pii_TU_S29231_100 | pA_S29231_100   | 10  | 2020-01-01 |
      | pipB_S29231_100          | pii_TU_S29231_100 | pB_S29231_100   | 5   | 2020-01-01 |

    # Order A — 2 lines: pA qty 10 + pB qty 5 → DESADV A must contain exactly those 2 lines
    And metasfresh contains C_Orders:
      | Identifier   | IsSOTrx | C_BPartner_ID  | DateOrdered | POReference                 |
      | oA_S29231    | true    | bp_S29231_100  | 2026-05-20  | PO_A_S29231_100_@Date@      |
    And metasfresh contains C_OrderLines:
      | Identifier     | C_Order_ID  | M_Product_ID    | QtyEntered | M_HU_PI_Item_Product_ID |
      | olA1_S29231    | oA_S29231   | pA_S29231_100   | 10         | pipA_S29231_100          |
      | olA2_S29231    | oA_S29231   | pB_S29231_100   | 5          | pipB_S29231_100          |

    When the order identified by oA_S29231 is completed

    # Order A must now have an EDI_Desadv_ID set (precondition for the export fix to matter)
    Then EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus |
      | dA_S29231                | bp_S29231_100            | oA_S29231             | P                |

    # Order B — 1 line: pB qty 7 → DESADV B must contain exactly that 1 line
    # pB appears in BOTH orders at DIFFERENT qtys (5 vs 7) — the projection check must
    # distinguish pB-in-A (qty 5) from pB-in-B (qty 7).
    And metasfresh contains C_Orders:
      | Identifier   | IsSOTrx | C_BPartner_ID  | DateOrdered | POReference                 |
      | oB_S29231    | true    | bp_S29231_100  | 2026-05-20  | PO_B_S29231_100_@Date@      |
    And metasfresh contains C_OrderLines:
      | Identifier     | C_Order_ID  | M_Product_ID    | QtyEntered | M_HU_PI_Item_Product_ID |
      | olB1_S29231    | oB_S29231   | pB_S29231_100   | 7          | pipB_S29231_100          |

    When the order identified by oB_S29231 is completed

    # Order B must also have its own EDI_Desadv_ID (distinct from A's)
    Then EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus |
      | dB_S29231                | bp_S29231_100            | oB_S29231             | P                |

    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes

    # All three shipment schedules (2 from order A, 1 from order B) must be ready before batching
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier  | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ssA1_S29231 | olA1_S29231    | N             | 10           |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier  | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ssA2_S29231 | olA2_S29231    | N             | 5            |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier  | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ssB1_S29231 | olB1_S29231    | N             | 7            |

    # Batch-generate ONE shipment covering all three schedules (the aggregated M_InOut)
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ssA1_S29231           |
      | ssA2_S29231           |
      | ssB1_S29231           |

    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID    | REST.Context.M_InOut_ID |
      | ssA1_S29231           | io_S29231_100 | io_S29231_100_ID        |

    # Wait for DESADV pack records to be written (async, triggered by M_InOut BEFORE_COMPLETE)
    # IsManual_IPA_SSCC18=true: this scenario does not set up M_HU_Attribute SSCC18 (no
    # real picked-LU); EDIDesadvPackService.createPackUsingJustInOutLine synthesises the SSCC
    # and sets IsManual_IPA_SSCC18=true. Pack-side SSCC sourced-from-LU is exercised
    # separately in ediDesadvAggregateHU.feature.
    # Consolidated multi-source-order shipment, multi-line orders: production creates ONE
    # pack per (source DESADV, M_InOutLine). Order A has 2 lines → DESADV A has 2 packs
    # (SeqNo 1, 2). Order B has 1 line → DESADV B has 1 pack (SeqNo 1).
    # Disambiguate each pack by (EDI_Desadv_ID, SeqNo) so each row matches exactly one.
    And after not more than 60s, EDI_Desadv_Pack records are found:
      | EDI_Desadv_Pack_ID | EDI_Desadv_ID.Identifier | IsManual_IPA_SSCC18 | SeqNo |
      | packA1_S29231      | dA_S29231                | true                | 1     |
      | packA2_S29231      | dA_S29231                | true                | 2     |
      | packB_S29231       | dB_S29231                | true                | 1     |

    # ─── CORE ASSERTION ───────────────────────────
    # The REST endpoint must return exactly 2 elements — one per source-order DESADV.
    # Asserted at header level (POReference + EDI_Desadv_ID pairing per element) AND
    # line level (every LineItem.DesadvLine.Order_POReference belongs to its element's source order).
    And the following API_Audit_Config records are created:
      | Identifier    | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_S29231_100  | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@io_S29231_100_ID@"
    }
  ]
}
    """
    # Header+line intersection: 2 elements, each with all line items belonging to its source order.
    # ExpectedQtyDeliveredPerOrder is intentionally absent from the intersection step;
    # per-line qty verification is handled by the strict-projection step below.
    Then verify DESADV JSON export response has multi-source-order intersection:
      | ExpectedRowCount | DistinctDesadvIds | OrderA_Identifier | OrderB_Identifier | ExpectedQtyDeliveredPerOrder |
      | 2                | 2                 | oA_S29231         | oB_S29231         | 0                            |

    # ─── STRICT PROJECTION ASSERTION ──────────────────────────────────────────────────────────────
    # Each DESADV element must be an exact projection of its source order's lines: correct
    # LineItem count, correct product set (DesadvLine.Product.SupplierProductNo), correct qty
    # multiset (QtyDeliveredInDesadvLineUOM). pB appears in BOTH DESADVs at different qtys
    # (5 in A, 7 in B) — this distinguishes per-line ownership from a naive product-set check.
    # Pack-item dimensions are verified at LineItem level (sorted by Line asc).
    # Per EDIDesadvPackService.createPackUsingJustInOutLine: QtyCUsPerLU stored = min(qtyDelivered, maxLUCapacity)
    # (the ACTUAL fill of this LU, not the LU's max capacity), and QtyTU = ceil(qtyInLU / QtyCUsPerTU).
    # In DESADV A, the consolidated-shipment InOutLine ordering puts pB before pA (independent of
    # C_OrderLine sequence) → Line 10 = pB and Line 20 = pA. Verified by running the test.
    # - DESADV A: pB (Line 10) qty=5,  TU-cap=5,  LU-max=100 → QtyTU=1, QtyCUsPerTU=5,  QtyCUsPerLU=5
    #             pA (Line 20) qty=10, TU-cap=10, LU-max=200 → QtyTU=1, QtyCUsPerTU=10, QtyCUsPerLU=10
    # - DESADV B: pB (Line 10) qty=7,  TU-cap=5,  LU-max=100 → QtyTU=ceil(7/5)=2, QtyCUsPerTU=5, QtyCUsPerLU=7
    # The distinct QtyCUsPerTU values (10 vs 5) across DESADVs prove the projection preserves
    # each source order's pack-item configuration rather than mixing them.
    Then verify DESADV JSON export response is a strict projection of source orders:
      | DESADV_Identifier | Order_Identifier | ExpectedLineCount | ExpectedProductIdentifiers  | ExpectedQtys | ExpectedQtyTUs | ExpectedQtyCUsPerTU | ExpectedQtyCUsPerLU |
      | dA_S29231         | oA_S29231        | 2                 | pA_S29231_100,pB_S29231_100 | 10,5         | 1,1            | 5,10                | 5,10                |
      | dB_S29231         | oB_S29231        | 1                 | pB_S29231_100               | 7            | 2              | 5                   | 7                   |


  @Id:S29231_110
  @from:cucumber
  Scenario: S29231_110 — One order, one shipment → export view emits exactly one DESADV JSON (1-order regression)
  ## Single-order baseline regression. A single EDI-configured order is completed and
  ## generates one M_InOut. The export view M_InOut_Export_EDI_DESADV_JSON_V must still
  ## return exactly 1 row for that M_InOut (1-source-order case not broken by junction logic).

    Given set sys config boolean value true for sys config de.metas.report.jasper.IsMockReportService
    And metasfresh is configured for One-DESADV-Per-ORDERS
    And metasfresh initially has no EDI_Desadv_Pack_Item data
    And metasfresh initially has no EDI_Desadv_Pack data
    And destroy existing M_HUs
    And load M_Warehouse:
      | M_Warehouse_ID | Value        |
      | warehouseStd   | StdWarehouse |

    And metasfresh contains M_Products:
      | Identifier      |
      | p_S29231_110    |
    And metasfresh contains M_PricingSystems
      | Identifier      |
      | ps_S29231_110   |
    And metasfresh contains M_PriceLists
      | Identifier      | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx | IsTaxIncluded | PricePrecision |
      | pl_S29231_110   | ps_S29231_110      | DE           | EUR           | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier      | M_PriceList_ID  |
      | plv_S29231_110  | pl_S29231_110   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID  | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | plv_S29231_110         | p_S29231_110  | 10.0     | PCE      | Normal           |

    And metasfresh contains C_BPartners:
      | Identifier      | IsCustomer | M_PricingSystem_ID | GLN           |
      | bp_S29231_110   | Y          | ps_S29231_110      | 9900000291100 |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                |
      | bp_S29231_110 | true                 | 9900000291100         | edi_setting_S29231_110_bp |

    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID          |
      | pi_LU_S29231_110    |
      | pi_TU_S29231_110    |
      | pi_VHU_S29231_110   |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID  | M_HU_PI_ID          | HU_UnitType | IsCurrent |
      | piv_LU_S29231_110   | pi_LU_S29231_110    | LU          | Y         |
      | piv_TU_S29231_110   | pi_TU_S29231_110    | TU          | Y         |
      | piv_VHU_S29231_110  | pi_VHU_S29231_110   | V           | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID     | M_HU_PI_Version_ID  | Qty | ItemType | Included_HU_PI_ID   |
      | pii_LU_S29231_110   | piv_LU_S29231_110   | 20  | HU       | pi_TU_S29231_110    |
      | pii_TU_S29231_110   | piv_TU_S29231_110   | 0   | PM       |                     |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID   | M_Product_ID  | Qty | ValidFrom  |
      | pip_S29231_110          | pii_TU_S29231_110 | p_S29231_110  | 10  | 2020-01-01 |

    And metasfresh contains C_Orders:
      | Identifier   | IsSOTrx | C_BPartner_ID  | DateOrdered | POReference              |
      | o_S29231_110 | true    | bp_S29231_110  | 2026-05-20  | PO_S29231_110_@Date@     |
    And metasfresh contains C_OrderLines:
      | Identifier    | C_Order_ID   | M_Product_ID  | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_S29231_110 | o_S29231_110 | p_S29231_110  | 10         | pip_S29231_110          |

    When the order identified by o_S29231_110 is completed

    Then EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus |
      | d_S29231_110             | bp_S29231_110            | o_S29231_110          | P                |

    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes

    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier    | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ss_S29231_110 | ol_S29231_110  | N             | 10           |

    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_S29231_110         |

    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID    | REST.Context.M_InOut_ID |
      | ss_S29231_110         | io_S29231_110 | io_S29231_110_ID        |

    # IsManual_IPA_SSCC18=true: no M_HU_Attribute SSCC18 in this scenario — see TC1 note.
    And after not more than 60s, EDI_Desadv_Pack records are found:
      | EDI_Desadv_Pack_ID | IsManual_IPA_SSCC18 |
      | pack_S29231_110    | true                |

    # ─── CORE ASSERTION (TC2 regression predicate) ────────────────────────────
    # REST endpoint must still return exactly 1 element for the single-order case.
    # Line-level intersection asserted: the single element's LineItems must reference
    # the one source order's POReference and carry its delivered qty.
    And the following API_Audit_Config records are created:
      | Identifier    | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_S29231_110  | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@io_S29231_110_ID@"
    }
  ]
}
    """
    Then verify DESADV JSON export response has exactly 1 element matching:
      | Order_Identifier | ExpectedQtyDelivered |
      | o_S29231_110     | 10                   |


  # TC3 (N=3 generalisation) was removed: it exercises the same production code path as TC1
  # (per-line loop + sequencesByDesadv map) with no additional branch coverage.


  @Id:S29231_160
  @from:cucumber
  Scenario: S29231_160 — One order, two partial shipments → one DESADV linked to two M_InOuts via junction
  ## Covers the "1 DESADV → N M_InOuts" direction (partial deliveries on the same source order).
  ## S29231_100/110 cover the inverse ("N DESADVs → 1 M_InOut" — consolidated shipment).
  ## A single order with QtyEntered=20 is shipped in two partial M_InOuts of 10 each.
  ## The junction must end up with exactly 2 rows for the one EDI_Desadv, one per M_InOut.

    Given set sys config boolean value true for sys config de.metas.report.jasper.IsMockReportService
    And metasfresh is configured for One-DESADV-Per-ORDERS
    And metasfresh initially has no EDI_Desadv_Pack_Item data
    And metasfresh initially has no EDI_Desadv_Pack data
    And destroy existing M_HUs
    And load M_Warehouse:
      | M_Warehouse_ID | Value        |
      | warehouseStd   | StdWarehouse |

    And metasfresh contains M_Products:
      | Identifier      |
      | p_S29231_160    |
    And metasfresh contains M_PricingSystems
      | Identifier      |
      | ps_S29231_160   |
    And metasfresh contains M_PriceLists
      | Identifier      | M_PricingSystem_ID | C_Country_ID | C_Currency_ID | SOTrx | IsTaxIncluded | PricePrecision |
      | pl_S29231_160   | ps_S29231_160      | DE           | EUR           | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier      | M_PriceList_ID  |
      | plv_S29231_160  | pl_S29231_160   |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID  | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | plv_S29231_160         | p_S29231_160  | 10.0     | PCE      | Normal           |

    # BPartner: EDI DESADV recipient — gate condition for DESADV creation at order-complete
    And metasfresh contains C_BPartners:
      | Identifier      | IsCustomer | M_PricingSystem_ID | GLN           |
      | bp_S29231_160   | Y          | ps_S29231_160      | 9900000291600 |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                |
      | bp_S29231_160 | true                 | 9900000291600         | edi_setting_S29231_160_bp |

    # HU packing: LU holds up to 20 TUs, each TU holds 10 PCE
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID          |
      | pi_LU_S29231_160    |
      | pi_TU_S29231_160    |
      | pi_VHU_S29231_160   |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID  | M_HU_PI_ID          | HU_UnitType | IsCurrent |
      | piv_LU_S29231_160   | pi_LU_S29231_160    | LU          | Y         |
      | piv_TU_S29231_160   | pi_TU_S29231_160    | TU          | Y         |
      | piv_VHU_S29231_160  | pi_VHU_S29231_160   | V           | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID     | M_HU_PI_Version_ID  | Qty | ItemType | Included_HU_PI_ID   |
      | pii_LU_S29231_160   | piv_LU_S29231_160   | 20  | HU       | pi_TU_S29231_160    |
      | pii_TU_S29231_160   | piv_TU_S29231_160   | 0   | PM       |                     |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID   | M_Product_ID  | Qty | ValidFrom  |
      | pip_S29231_160          | pii_TU_S29231_160 | p_S29231_160  | 10  | 2020-01-01 |

    # Single order with QtyEntered=20 — large enough to be split into two complete-TU shipments of 10 each
    And metasfresh contains C_Orders:
      | Identifier   | IsSOTrx | C_BPartner_ID  | DateOrdered | POReference              |
      | o_S29231_160 | true    | bp_S29231_160  | 2026-05-20  | PO_S29231_160_@Date@     |
    And metasfresh contains C_OrderLines:
      | Identifier    | C_Order_ID   | M_Product_ID  | QtyEntered | M_HU_PI_Item_Product_ID |
      | ol_S29231_160 | o_S29231_160 | p_S29231_160  | 20         | pip_S29231_160          |

    When the order identified by o_S29231_160 is completed

    # Order-complete must create the single EDI_Desadv (one DESADV per ORDERS)
    Then EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus |
      | d_S29231_160             | bp_S29231_160            | o_S29231_160          | P                |

    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes

    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier    | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ss_S29231_160 | ol_S29231_160  | N             | 20           |

    # ─── First partial: ship 10 of 20 ──────────────────────────────────────────
    # QtyToDeliver_Override_For_M_ShipmentSchedule_ID is the workpackage-parameter name that
    # ShipmentScheduleWorkPackageParameters.PARAM_QtyToDeliver_Override resolves to; using the
    # short alias "QtyToDeliver_Override" does NOT match and results in no override being applied,
    # so the first run would consume all 20 PCE and the second would have nothing to ship.
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID | QtyToDeliver_Override_For_M_ShipmentSchedule_ID |
      | ss_S29231_160         | 10                                              |

    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID     | REST.Context.M_InOut_ID |
      | ss_S29231_160         | ioA_S29231_160 | ioA_S29231_160_ID       |

    # Wait for the schedule to reflect the first partial delivery before invoking the second
    # generate-shipments run.  Without this recompute-wait the second workpackage may see a
    # stale QtyToDeliver and produce no shipment (same pattern as duplicateShipmentLineGuard.feature).
    # QtyToDeliver is the settle signal: the recompute clears IsToRecompute before its transaction commits QtyToDeliver.
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier    | C_OrderLine_ID | IsToRecompute | QtyToDeliver |
      | ss_S29231_160 | ol_S29231_160  | N             | 10           |

    # ─── Second partial: ship the remaining 10 of 20 ───────────────────────────
    # Use OPT.IgnoreCreated to exclude the first M_InOut (otherwise the
    # 'M_InOut is found' step throws on size>1).
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID | QtyToDeliver_Override_For_M_ShipmentSchedule_ID |
      | ss_S29231_160         | 10                                              |

    Then after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID     | OPT.IgnoreCreated.M_InOut_ID.Identifier | REST.Context.M_InOut_ID |
      | ss_S29231_160         | ioB_S29231_160 | ioA_S29231_160                          | ioB_S29231_160_ID       |

    # Wait for DESADV packs (triggered synchronously by M_InOut BEFORE_COMPLETE — one pack per
    # M_InOut).  Both packs share the same EDI_Desadv_ID + IsManual_IPA_SSCC18, so we use SeqNo
    # to disambiguate: the pack created for ioA gets SeqNo=1, ioB gets SeqNo=2 (DesadvDAO uses
    # increment=1 starting from the max existing SeqNo, which is 0 after the initial delete).
    And after not more than 60s, EDI_Desadv_Pack records are found:
      | EDI_Desadv_Pack_ID | EDI_Desadv_ID.Identifier | IsManual_IPA_SSCC18 | OPT.SeqNo |
      | packA_S29231_160   | d_S29231_160             | true                | 1         |
      | packB_S29231_160   | d_S29231_160             | true                | 2         |

    # ─── CORE ASSERTION ───────────────────────────────────────────────────────
    # The EDI_Desadv_M_InOut junction must contain exactly 2 rows for the single
    # EDI_Desadv — one per partial M_InOut.
    Then EDI_Desadv_M_InOut records are found:
      | EDI_Desadv_ID | M_InOut_ID     | ExpectedRowCountForDesadv |
      | d_S29231_160  | ioA_S29231_160 | 2                         |
      | d_S29231_160  | ioB_S29231_160 | 2                         |

    # ─── PER-INOUT EXPORT ASSERTION ────────────────────────────────────────────
    # Each partial M_InOut's export view emits exactly 1 DESADV JSON (the shared
    # EDI_Desadv) whose LineItems carry only that partial's delivered qty (10).
    # This complements the junction-count assertion: the junction proves the link
    # exists; this proves the export uses it correctly to emit per-M_InOut JSONs.
    And the following API_Audit_Config records are created:
      | Identifier       | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_S29231_160     | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@ioA_S29231_160_ID@"
    }
  ]
}
    """
    Then verify DESADV JSON export response has exactly 1 element matching:
      | Order_Identifier | ExpectedQtyDelivered |
      | o_S29231_160     | 10                   |

    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
    "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@ioB_S29231_160_ID@"
    }
  ]
}
    """
    Then verify DESADV JSON export response has exactly 1 element matching:
      | Order_Identifier | ExpectedQtyDelivered |
      | o_S29231_160     | 10                   |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario Outline: DESADV line of an order from the data source <dataSource> carries the buyer-order-number flag <flag>
    Given metasfresh contains C_BPartners without locations:
      | Identifier  | IsCustomer | IsVendor | M_PricingSystem_ID |
      | customerGln | Y          | N        | pricingSystem      |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                  |
      | customerGln   | true                 | 1234567890            | edi_setting_postgrest_gln_1 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier          | C_BPartner_ID | IsShipToDefault | IsBillToDefault | GLN           |
      | customerGlnLocation | customerGln   | Y               | Y               | <gln>         |
    And metasfresh contains M_Products:
      | Identifier | Name                      |
      | product    | desadvPoRefD1<key>Product |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    When a 'POST' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/bulk' and fulfills with '201' status code
  """
{
    "requests": [
        {
            "orgCode": "001",
            "externalHeaderId": "desadvPoRefHeader<key>",
            "externalLineId": "desadvPoRefHeader<key>_1",
            "externalSystemCode": "Shopware6",
            "dataSource": "int-<dataSource>",
            "bpartner": {
                "bpartnerIdentifier": "gln-<gln>",
                "bpartnerLocationIdentifier": "gln-<gln>"
            },
            "dateRequired": "2025-05-16",
            "dateOrdered": "2025-05-15",
            "orderDocType": "SalesOrder",
            "paymentTerm": "val-1000002",
            "productIdentifier": "val-desadvPoRefD1<key>Product",
            "packingMaterialId": @huPIP_ID@,
            "qty": 1,
            "currencyCode": "EUR",
            "discount": 0,
            "poReference": "<ref>",
            "deliveryViaRule": "S",
            "deliveryRule": "F"
        }
    ]
}
"""
    And process metasfresh response JsonOLCandCreateBulkResponse
      | C_OLCand_ID.Identifier |
      | olCand_1               |
    And a 'PUT' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/process' and fulfills with '200' status code
"""
{
    "externalHeaderId": "desadvPoRefHeader<key>",
    "externalSystemCode": "Shopware6",
    "ship": false,
    "invoice": false,
    "closeOrder": false
}
"""
    And process metasfresh response
      | C_Order_ID.Identifier |
      | order_1               |
    And validate the created orders
      | C_Order_ID.Identifier | POReference | processed | DocStatus |
      | order_1               | <ref>       | true      | CO        |
    And validate the created order lines
      | C_OrderLine_ID.Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyOrdered |
      | ol_1                      | order_1               | product                 | 10         |
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_1       | ol_1                      | N             | 10           |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_1                             | D            | true                | false       |
    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID |
      | ss_1                             | shipment_1            | shipment_ID             |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "Order_POReference": "<ref>",
      "Order_IsPOReferenceBuyerOrderNo": <flag>,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": "<ref>", "Order_IsPOReferenceBuyerOrderNo": <flag> } } ] } ]
    }
  }
]
    """

    Examples:
      | key     | dataSource                | ref        | flag  | gln           |
      | Ecosio  | DEST.de.metas.edi.ecosio  | 0021234501 | true  | 4337010332011 |
      | Eddyson | DEST.de.metas.edi.eddyson | 0021234502 | true  | 4337010332012 |
      | Excel   | DEST.de.metas.edi.excel   | 0021234503 | false | 4337010332013 |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario: DESADV line of a flagged order whose POReference was changed before shipping has flag false next to the new reference
    Given metasfresh contains C_BPartners without locations:
      | Identifier  | IsCustomer | IsVendor | M_PricingSystem_ID |
      | customerGln | Y          | N        | pricingSystem      |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                  |
      | customerGln   | true                 | 1234567890            | edi_setting_postgrest_gln_1 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier          | C_BPartner_ID | IsShipToDefault | IsBillToDefault | GLN           |
      | customerGlnLocation | customerGln   | Y               | Y               | 4337010332021 |
    And metasfresh contains M_Products:
      | Identifier | Name                 |
      | product    | desadvPoRefD4Product |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    When a 'POST' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/bulk' and fulfills with '201' status code
  """
{
    "requests": [
        {
            "orgCode": "001",
            "externalHeaderId": "desadvPoRefHeaderD4",
            "externalLineId": "desadvPoRefHeaderD4_1",
            "externalSystemCode": "Shopware6",
            "dataSource": "int-DEST.de.metas.edi.ecosio",
            "bpartner": {
                "bpartnerIdentifier": "gln-4337010332021",
                "bpartnerLocationIdentifier": "gln-4337010332021"
            },
            "dateRequired": "2025-05-16",
            "dateOrdered": "2025-05-15",
            "orderDocType": "SalesOrder",
            "paymentTerm": "val-1000002",
            "productIdentifier": "val-desadvPoRefD4Product",
            "packingMaterialId": @huPIP_ID@,
            "qty": 1,
            "currencyCode": "EUR",
            "discount": 0,
            "poReference": "0021234568",
            "deliveryViaRule": "S",
            "deliveryRule": "F"
        }
    ]
}
"""
    And process metasfresh response JsonOLCandCreateBulkResponse
      | C_OLCand_ID.Identifier |
      | olCand_1               |
    And a 'PUT' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/process' and fulfills with '200' status code
"""
{
    "externalHeaderId": "desadvPoRefHeaderD4",
    "externalSystemCode": "Shopware6",
    "ship": false,
    "invoice": false,
    "closeOrder": false
}
"""
    And process metasfresh response
      | C_Order_ID.Identifier |
      | order_1               |
    And validate the created orders
      | C_Order_ID.Identifier | POReference | processed | DocStatus |
      | order_1               | 0021234568  | true      | CO        |
    And validate the created order lines
      | C_OrderLine_ID.Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyOrdered |
      | ol_1                      | order_1               | product                 | 10         |
    And update order
      | C_Order_ID.Identifier | POReference |
      | order_1               | 0029999993  |
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_1       | ol_1                      | N             | 10           |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_1                             | D            | true                | false       |
    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID |
      | ss_1                             | shipment_1            | shipment_ID             |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "Order_POReference": "0029999993",
      "Order_IsPOReferenceBuyerOrderNo": false,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": "0029999993", "Order_IsPOReferenceBuyerOrderNo": false } } ] } ]
    }
  }
]
    """


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario: DESADV line of a flagged order keeps the flag when the POReference is changed on the shipment only
    Given metasfresh contains C_BPartners without locations:
      | Identifier  | IsCustomer | IsVendor | M_PricingSystem_ID |
      | customerGln | Y          | N        | pricingSystem      |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                  |
      | customerGln   | true                 | 1234567890            | edi_setting_postgrest_gln_1 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier          | C_BPartner_ID | IsShipToDefault | IsBillToDefault | GLN           |
      | customerGlnLocation | customerGln   | Y               | Y               | 4337010332031 |
    And metasfresh contains M_Products:
      | Identifier | Name                 |
      | product    | desadvPoRefD5Product |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    When a 'POST' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/bulk' and fulfills with '201' status code
  """
{
    "requests": [
        {
            "orgCode": "001",
            "externalHeaderId": "desadvPoRefHeaderD5",
            "externalLineId": "desadvPoRefHeaderD5_1",
            "externalSystemCode": "Shopware6",
            "dataSource": "int-DEST.de.metas.edi.ecosio",
            "bpartner": {
                "bpartnerIdentifier": "gln-4337010332031",
                "bpartnerLocationIdentifier": "gln-4337010332031"
            },
            "dateRequired": "2025-05-16",
            "dateOrdered": "2025-05-15",
            "orderDocType": "SalesOrder",
            "paymentTerm": "val-1000002",
            "productIdentifier": "val-desadvPoRefD5Product",
            "packingMaterialId": @huPIP_ID@,
            "qty": 1,
            "currencyCode": "EUR",
            "discount": 0,
            "poReference": "0021234569",
            "deliveryViaRule": "S",
            "deliveryRule": "F"
        }
    ]
}
"""
    And process metasfresh response JsonOLCandCreateBulkResponse
      | C_OLCand_ID.Identifier |
      | olCand_1               |
    And a 'PUT' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/process' and fulfills with '200' status code
"""
{
    "externalHeaderId": "desadvPoRefHeaderD5",
    "externalSystemCode": "Shopware6",
    "ship": false,
    "invoice": false,
    "closeOrder": false
}
"""
    And process metasfresh response
      | C_Order_ID.Identifier |
      | order_1               |
    And validate the created orders
      | C_Order_ID.Identifier | POReference | processed | DocStatus |
      | order_1               | 0021234569  | true      | CO        |
    And validate the created order lines
      | C_OrderLine_ID.Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyOrdered |
      | ol_1                      | order_1               | product                 | 10         |
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_1       | ol_1                      | N             | 10           |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_1                             | D            | true                | false       |
    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID |
      | ss_1                             | shipment_1            | shipment_ID             |
    And update M_InOut:
      | M_InOut_ID | POReference  |
      | shipment_1 | SHIPMENT-REF |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "Order_POReference": "0021234569",
      "Order_IsPOReferenceBuyerOrderNo": true,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234569", "Order_IsPOReferenceBuyerOrderNo": true } } ] } ]
    }
  }
]
    """


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario: DESADVs of one consolidated shipment over two orders give each line the flag of its own order
    Given metasfresh is configured for One-DESADV-Per-ORDERS
    And metasfresh contains M_Products:
      | Identifier | Name                 |
      | product    | desadvPoRefD6Product |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | POReference |
      | order_A    | true    | customer1     | 2025-05-15  | 2025-05-16Z  | 0021234570  |
      | order_B    | true    | customer1     | 2025-05-15  | 2025-05-16Z  | REF-B       |
    And update order
      | C_Order_ID.Identifier | IsPOReferenceBuyerOrderNo |
      | order_A               | true                      |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | M_HU_PI_Item_Product_ID.Identifier |
      | ol_A       | order_A               | product                 | 10         | huPIP                              |
      | ol_B       | order_B               | product                 | 20         | huPIP                              |
    And the order identified by order_A is completed
    And the order identified by order_B is completed
    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | desadv_A                 | customer1                | order_A               | P                | desadv_A_ID  |
    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | desadv_B                 | customer1                | order_B               | P                | desadv_B_ID  |
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_A       | ol_A                      | N             | 10           |
      | ss_B       | ol_B                      | N             | 20           |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_A                  |
      | ss_B                  |
    Then after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID  | REST.Context.M_InOut_ID |
      | ss_A                  | shipment_AB | shipment_ID             |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "EDI_Desadv_ID": @desadv_A_ID@,
      "Order_POReference": "0021234570",
      "Order_IsPOReferenceBuyerOrderNo": true,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234570", "Order_IsPOReferenceBuyerOrderNo": true } } ] } ]
    }
  },
  {
    "metasfresh_DESADV": {
      "EDI_Desadv_ID": @desadv_B_ID@,
      "Order_POReference": "REF-B",
      "Order_IsPOReferenceBuyerOrderNo": false,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": "REF-B", "Order_IsPOReferenceBuyerOrderNo": false } } ] } ]
    }
  }
]
    """


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario Outline: DESADV packed line and unshipped line of an order carry the order's flag <ticked>
    Given metasfresh contains M_Products:
      | Identifier | Name                      |
      | product    | desadvPoRefD2<key>Product |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    And metasfresh contains M_Products:
      | Identifier  | Name                          |
      | productOpen | desadvPoRefD2<key>OpenProduct |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_open    | salesPLV                          | productOpen             | 3.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP_open              | huPI_Item_TU    | productOpen  | 10  | 2025-01-01 |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | POReference |
      | order_1    | true    | customer1     | 2025-05-15  | 2025-05-16Z  | <ref>       |
    And update order
      | C_Order_ID.Identifier | IsPOReferenceBuyerOrderNo |
      | order_1               | <ticked>                  |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | M_HU_PI_Item_Product_ID.Identifier |
      | ol_1       | order_1               | product                 | 10         | huPIP                              |
      | ol_open    | order_1               | productOpen             | 20         | huPIP_open                         |
    And the order identified by order_1 is completed
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_1       | ol_1                      | N             | 10           |
      | ss_open    | ol_open                   | N             | 20           |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_1                             | D            | true                | false       |
    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID |
      | ss_1                             | shipment_1            | shipment_ID             |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "Order_POReference": "<ref>",
      "Order_IsPOReferenceBuyerOrderNo": <ticked>,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": "<ref>", "Order_IsPOReferenceBuyerOrderNo": <ticked> } } ] } ],
      "DesadvLineWithNoPacking": [ { "DesadvLine": { "Order_POReference": "<ref>", "Order_IsPOReferenceBuyerOrderNo": <ticked> } } ]
    }
  }
]
    """

    Examples:
      | key      | ref        | ticked |
      | Ticked   | 0027654301 | true   |
      | Unticked | 0027654302 | false  |


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario: DESADV header of an EDI-channel order carries the order's reference and flag true
    Given metasfresh contains C_BPartners without locations:
      | Identifier  | IsCustomer | IsVendor | M_PricingSystem_ID |
      | customerGln | Y          | N        | pricingSystem      |
    And metasfresh contains C_BPartner_EDI_Setting:
      | C_BPartner_ID | IsEdiDesadvRecipient | EdiDesadvRecipientGLN | Identifier                  |
      | customerGln   | true                 | 1234567890            | edi_setting_postgrest_gln_1 |
    And metasfresh contains C_BPartner_Locations:
      | Identifier          | C_BPartner_ID | IsShipToDefault | IsBillToDefault | GLN           |
      | customerGlnLocation | customerGln   | Y               | Y               | 4337010332091 |
    And metasfresh contains M_Products:
      | Identifier | Name                   |
      | product    | desadvPoRefD1H1Product |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    When a 'POST' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/bulk' and fulfills with '201' status code
  """
{
    "requests": [
        {
            "orgCode": "001",
            "externalHeaderId": "desadvPoRefHeaderH1",
            "externalLineId": "desadvPoRefHeaderH1_1",
            "externalSystemCode": "Shopware6",
            "dataSource": "int-DEST.de.metas.edi.eddyson",
            "bpartner": {
                "bpartnerIdentifier": "gln-4337010332091",
                "bpartnerLocationIdentifier": "gln-4337010332091"
            },
            "dateRequired": "2025-05-16",
            "dateOrdered": "2025-05-15",
            "orderDocType": "SalesOrder",
            "paymentTerm": "val-1000002",
            "productIdentifier": "val-desadvPoRefD1H1Product",
            "packingMaterialId": @huPIP_ID@,
            "qty": 1,
            "currencyCode": "EUR",
            "discount": 0,
            "poReference": "0021234581",
            "deliveryViaRule": "S",
            "deliveryRule": "F"
        }
    ]
}
"""
    And process metasfresh response JsonOLCandCreateBulkResponse
      | C_OLCand_ID.Identifier |
      | olCand_1               |
    And a 'PUT' request with the below payload is sent to the metasfresh REST-API 'api/v2/orders/sales/candidates/process' and fulfills with '200' status code
"""
{
    "externalHeaderId": "desadvPoRefHeaderH1",
    "externalSystemCode": "Shopware6",
    "ship": false,
    "invoice": false,
    "closeOrder": false
}
"""
    And process metasfresh response
      | C_Order_ID.Identifier |
      | order_1               |
    And validate the created orders
      | C_Order_ID.Identifier | POReference | processed | DocStatus |
      | order_1               | 0021234581       | true      | CO        |
    And validate the created order lines
      | C_OrderLine_ID.Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyOrdered |
      | ol_1                      | order_1               | product                 | 10         |
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_1       | ol_1                      | N             | 10           |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_1                             | D            | true                | false       |
    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID |
      | ss_1                             | shipment_1            | shipment_ID             |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "Version": "0.3",
      "Order_POReference": "0021234581",
      "Order_IsPOReferenceBuyerOrderNo": true,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234581", "Order_IsPOReferenceBuyerOrderNo": true } } ] } ]
    }
  }
]
    """


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario: DESADV header over two orders in one DESADV shows their common reference and is empty once the references differ
    Given temporarily set sys config boolean value false for sys config 'de.metas.edi.desadv.MatchUsingC_Order_ID'
    And metasfresh is configured for One-DESADV-Per-ORDERS
    And metasfresh contains M_Products:
      | Identifier | Name                 |
      | product    | desadvHdrProductH2 |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | POReference |
      | order_A    | true    | customer1     | 2025-05-15  | 2025-05-16Z  | 0021234582  |
      | order_B    | true    | customer1     | 2025-05-15  | 2025-05-16Z  | 0021234582  |
    And update order
      | C_Order_ID.Identifier | IsPOReferenceBuyerOrderNo |
      | order_A               | true                      |
      | order_B               | true                      |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | M_HU_PI_Item_Product_ID.Identifier |
      | ol_A       | order_A               | product                 | 10         | huPIP                              |
      | ol_B       | order_B               | product                 | 20         | huPIP                              |
    And the order identified by order_A is completed
    And the order identified by order_B is completed
    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | desadv_A                 | customer1                | order_A               | P                | desadv_A_ID  |
    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | desadv_B                 | customer1                | order_B               | P                | desadv_B_ID  |
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_A       | ol_A                      | N             | 10           |
      | ss_B       | ol_B                      | N             | 20           |
    When 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_A                  |
      | ss_B                  |
    Then after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID | M_InOut_ID  | REST.Context.M_InOut_ID |
      | ss_A                  | shipment_AB | shipment_ID             |

    # same reference on both orders: one DESADV element, header reference and flag true
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "EDI_Desadv_ID": @desadv_A_ID@,
      "Order_POReference": "0021234582",
      "Order_IsPOReferenceBuyerOrderNo": true,
      "Packings": [
        { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234582", "Order_IsPOReferenceBuyerOrderNo": true } } ] },
        { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234582", "Order_IsPOReferenceBuyerOrderNo": true } } ] }
      ]
    }
  }
]
    """

    # the customer unticks the flag of order B: same reference on both lines, but different flags, so the header flag is false
    When update order
      | C_Order_ID.Identifier | IsPOReferenceBuyerOrderNo |
      | order_B               | false                     |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "EDI_Desadv_ID": @desadv_A_ID@,
      "Order_POReference": "0021234582",
      "Order_IsPOReferenceBuyerOrderNo": false,
      "Packings": [
        { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234582", "Order_IsPOReferenceBuyerOrderNo": true } } ] },
        { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234582", "Order_IsPOReferenceBuyerOrderNo": false } } ] }
      ]
    }
  }
]
    """

    # the customer changes the reference of order B: the lines now carry two references, the header reference is empty
    When update order
      | C_Order_ID.Identifier | POReference |
      | order_B               | 0021234583  |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "EDI_Desadv_ID": @desadv_A_ID@,
      "Order_POReference": null,
      "Order_IsPOReferenceBuyerOrderNo": false,
      "Packings": [
        { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234582", "Order_IsPOReferenceBuyerOrderNo": true } } ] },
        { "LineItems": [ { "DesadvLine": { "Order_POReference": "0021234583", "Order_IsPOReferenceBuyerOrderNo": false } } ] }
      ]
    }
  }
]
    """


# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
# ############################################################################################################################################
  Scenario: DESADV header keeps the DESADV's reference and flag false once the order's reference is cleared
    Given metasfresh is configured for One-DESADV-Per-ORDERS
    And metasfresh contains M_Products:
      | Identifier | Name                 |
      | product    | desadvHdrProductH3 |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_product | salesPLV                          | product                 | 5.00     | PCE               | Normal                        |
    And metasfresh contains M_HU_PI:
      | M_HU_PI_ID |
      | huPI_LU    |
      | huPI_TU    |
    And metasfresh contains M_HU_PI_Version:
      | M_HU_PI_Version_ID | M_HU_PI_ID | HU_UnitType | IsCurrent |
      | huPIV_LU           | huPI_LU    | LU          | Y         |
      | huPIV_TU           | huPI_TU    | TU          | Y         |
    And metasfresh contains M_HU_PI_Item:
      | M_HU_PI_Item_ID.Identifier | M_HU_PI_Version_ID | Qty | ItemType | Included_HU_PI_ID |
      | huPI_Item_LU               | huPIV_LU           | 10  | HU       | huPI_TU           |
      | huPI_Item_TU               | huPIV_TU           | 0   | PM       |                   |
    And metasfresh contains M_HU_PI_Item_Product:
      | M_HU_PI_Item_Product_ID | REST.Context | M_HU_PI_Item_ID | M_Product_ID | Qty | ValidFrom  |
      | huPIP                   | huPIP_ID     | huPI_Item_TU    | product      | 10  | 2025-01-01 |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | DateOrdered | DatePromised | POReference |
      | order_1    | true    | customer1     | 2025-05-15  | 2025-05-16Z  | 0021234584  |
    And update order
      | C_Order_ID.Identifier | IsPOReferenceBuyerOrderNo |
      | order_1               | true                      |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | M_HU_PI_Item_Product_ID.Identifier |
      | ol_1       | order_1               | product                 | 10         | huPIP                              |
    And the order identified by order_1 is completed
    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier | EDI_ExportStatus | REST.Context |
      | desadv_1                 | customer1                | order_1               | P                | desadv_1_ID  |
    And wait until de.metas.material rabbitMQ queue is empty or throw exception after 5 minutes
    And after not more than 180s, M_ShipmentSchedules are found:
      | Identifier | C_OrderLine_ID.Identifier | IsToRecompute | QtyToDeliver |
      | ss_1       | ol_1                      | N             | 10           |
    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | ss_1                             | D            | true                | false       |
    And after not more than 180s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier | REST.Context.M_InOut_ID |
      | ss_1                             | shipment_1            | shipment_ID             |

    # the customer clears the reference of the order: the line functions read the live order, so no line carries a reference
    When update order
      | C_Order_ID.Identifier | POReference |
      | order_1               | null        |
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | OPT.Method | OPT.PathPrefix   | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | c_1        | 10    | GET        | api/v2/processes | N                     | Y                                | N                 |
    And add HTTP headers
      | Key          | Value                          |
      | Content-Type | application/json;charset=UTF-8 |
      | accept       | application/json;charset=UTF-8 |
    When a 'POST' request with the below payload and headers from context is sent to the metasfresh REST-API 'api/v2/processes/M_InOut_EDI_Export_JSON/invoke' and fulfills with '200' status code
    """
{
  "processParameters": [
    {
      "name": "M_InOut_ID",
      "value": "@shipment_ID@"
    }
  ]
}
    """
    Then the metasfresh REST-API responds with
    """
[
  {
    "metasfresh_DESADV": {
      "EDI_Desadv_ID": @desadv_1_ID@,
      "Order_POReference": "0021234584",
      "Order_IsPOReferenceBuyerOrderNo": false,
      "Packings": [ { "LineItems": [ { "DesadvLine": { "Order_POReference": null, "Order_IsPOReferenceBuyerOrderNo": false } } ] } ]
    }
  }
]
    """
