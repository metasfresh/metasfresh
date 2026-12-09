@from:cucumber
@allure.label.epic:E2200_Automatic_Tax_Determination
@allure.label.feature:F66040_Business_Partner_VAT_ID_Validation
@ghActions:run_on_executor6
Feature: Tax-free intra-community invoice carries the buyer's Dutch VAT ID of the delivery address and the final destination
## The case: a German buyer receives goods in the Netherlands, so its Dutch VAT ID must be used on the invoice.
  - German buyers buy goods. Each buyer is billed at its single German address; its German VAT ID sits on the partner. There is no second German address.
  - The goods always go to the Netherlands, to a logistics service provider's warehouse (a cold store), never to the buyer itself. ONE such warehouse serves SEVERAL buyers.
  - Each buyer is VAT-registered in the Netherlands (fiscal representative) and has its own Dutch VAT ID.
  - Master data: the warehouse partner holds ONE delivery address PER BUYER, each carrying THAT buyer's Dutch VAT ID. The warehouse partner has a Dutch VAT ID of its own on its header, which must never be presented as the buyer's.
  - The buyer places the order itself and uses "Abweichende Lieferadresse" (drop-ship): the delivery partner is the warehouse operator and the delivery address is the buyer's address at the warehouse.
  - Expected: the shipment goes to that warehouse address; the invoice is billed to the buyer's German address with the 0 % tax-free intra-community tax (EN 16931 category K); it carries the buyer's Dutch VAT ID (neither the German one nor the warehouse's), the final destination and the exemption note.
  - At completion the buyer's VAT ID and the destination are stored on the invoice. The printed invoice and the CII e-invoice (ZUGFeRD, BT-48 = the buyer's Dutch VAT ID, deliver-to = the warehouse address) read them from there.
  - A secondary route stays covered: the warehouse operator places the order and the buyer is the bill-to partner.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And metasfresh has date and time 2024-05-10T08:00:00+02:00[Europe/Berlin]
    And all periods are open
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And set sys config boolean value false for sys config de.metas.fresh.ordercheckup.FailIfOrderWarehouseHasNoPlant
    And set sys config boolean value false for sys config de.metas.payment.esr.Enabled

    # ── Seller: own organization with a conformant organization business partner (as the CII mapper reads it) ──
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Value     | Name           | IsBuyerVATaxIDRequiredOnDelivery |
      | sellerOrg            | BVDSELLER | Seller Org BVD | true                             |
    And metasfresh contains M_PricingSystems
      | Identifier | Name           | Value          |
      | ps_1       | pricing_system | pricing_system |
    And metasfresh contains C_BPartners without locations:
      | Identifier    | Value | Name             | CompanyName      | M_PricingSystem_ID | VATaxID     | AD_OrgBP_ID.Identifier |
      | seller_org_bp | bvd   | Test Seller GmbH | Test Seller GmbH | ps_1               | DE100000008 | sellerOrg              |
    And metasfresh contains C_BPartner_Locations:
      | Identifier      | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City   | Postal | Address1       |
      | seller_location | 4099999000102 | seller_org_bp            | true         | true         | DE           | Berlin | 10115  | Musterstraße 1 |
    And metasfresh contains AD_Users:
      | Identifier     | Name           | OPT.EMail                | OPT.Phone        | OPT.C_BPartner_ID.Identifier | OPT.C_BPartner_Location_ID.Identifier | IsDefaultContact |
      | seller_contact | Max Mustermann | max.mustermann@muster.de | +49 30 123456789 | seller_org_bp                | seller_location                       | Y                |
    And metasfresh contains C_BP_BankAccount
      | Identifier  | C_BPartner_ID | C_Currency_ID | IBAN                   |
      | seller_bank | seller_org_bp | EUR           | DE89370400440532013000 |
    And metasfresh contains AD_OrgInfo:
      | AD_OrgInfo_ID.Identifier | AD_Org_ID.Identifier | Org_BPartner_ID.Identifier | OrgBP_Location_ID.Identifier |
      | sellerOrgInfo            | sellerOrg            | seller_org_bp              | seller_location              |
    And metasfresh contains M_Warehouse:
      | M_Warehouse_ID | OPT.C_BPartner_ID | OPT.C_BPartner_Location_ID |
      | warehouse      | seller_org_bp     | seller_location            |

    # ── Price lists for the German bill-to and the Dutch delivery country ──
    And metasfresh contains M_Products:
      | Identifier |
      | product    |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID | C_Country.CountryCode | C_Currency.ISO_Code | SOTrx |
      | pl_DE      | ps_1               | DE                    | EUR                 | true  |
      | pl_NL      | ps_1               | NL                    | EUR                 | true  |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID |
      | plv_DE     | pl_DE          |
      | plv_NL     | pl_NL          |

    # ── Taxes: 19 % inside Germany; 0 % tax-free intra-community supply to the Netherlands (category K), which needs a VAT ID ──
    And metasfresh contains C_TaxCategory
      | Identifier  |
      | taxCategory |
    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID | Rate | C_Country_ID.CountryCode | To_Country_ID.CountryCode | AD_Org_ID | SeqNo | TypeOfDestCountry   | IsTaxExempt | EN16931VATCategory | RequiresTaxCertificate | TaxNote                                                                        |
      | tax19      | taxCategory      | 19   | DE                       | DE                        | sellerOrg | 10    | DOMESTIC            | N           | S                  | Y                      |                                                                                |
      | taxFree    | taxCategory      | 0    | DE                       | NL                        | sellerOrg | 20    | WITHIN_COUNTRY_AREA | Y           | K                  | Y                      | Steuerfreie innergemeinschaftliche Lieferung gemäß § 4 Nr. 1b i.V.m. § 6a UStG |
    And metasfresh contains M_ProductPrices
      | M_PriceList_Version_ID | M_Product_ID | PriceStd | C_UOM_ID | C_TaxCategory_ID |
      | plv_DE                 | product      | 10.0     | PCE      | taxCategory      |
      | plv_NL                 | product      | 10.0     | PCE      | taxCategory      |

    # ── Buyer A in Germany, a ZUGFeRD e-invoice recipient, billed at its single German address ──
    And metasfresh contains C_BPartners without locations:
      | Identifier | Name              | M_PricingSystem_ID | OPT.IsCustomer | VATaxID     | IsEInvoiceRecipeint | EInvoiceType | EInvoice_BuyerReference | OPT.AD_Language | OPT.InvoiceRule |
      | buyer      | Test Buyer A GmbH | ps_1               | Y              | DE100000016 | Y                   | Z            | 991-1234512345-06       | de_DE           | D               |
    And metasfresh contains C_BPartner_Locations:
      | Identifier         | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City    | Postal | Address1    |
      | buyer_billLocation | 4088888000103 | buyer                    | false        | true         | DE           | Hamburg | 20095  | Käuferweg 5 |
    # ── Cold-store warehouse operator in the Netherlands, a separate partner with a VAT ID of its own; its delivery address for the buyer carries the buyer's VAT ID ──
    And metasfresh contains C_BPartners without locations:
      | Identifier        | Name                    | M_PricingSystem_ID | OPT.IsCustomer | VATaxID        | OPT.InvoiceRule |
      | warehouseOperator | Test Cold Store NL B.V. | ps_1               | Y              | NL100000034B01 | D               |

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC1
  Scenario: Reference case - the buyer orders with a deviating delivery address to its address at the warehouse; invoice carries the buyer's Dutch VAT ID and the destination; later master-data edits change nothing
    Given metasfresh contains C_BPartner_Locations:
      | Identifier        | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | VATaxID        | OPT.Name                    |
      | warehouseLocation | 4077777000103 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | NL100000010B01 | Cold Store NL - for Buyer A |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order      | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation        | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment              | shipmentSchedule                 | D                 | Y                  |

    # ── The goods go to the buyer's address at the warehouse (the deviating delivery address), not to the buyer's own German address ──
    And validate the created shipments
      | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | processed | DocStatus |
      | shipment              | warehouseOperator        | warehouseLocation                 | true      | CO        |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate                  | orderLine                 | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidate                  | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidate                  | invoice                 | IP        |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus |
      | invoice                 | buyer                    | buyer_billLocation                | IP        |
    And the invoice identified by invoice is completed

    # ── AC: 0 % tax-free supply, billed to the German buyer; the snapshot holds the buyer's Dutch VAT ID (not the operator's) and the destination ──
    Then validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID | Processed |
      | invoiceLine                 | invoice                 | product                 | 10          | taxFree  | true      |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus | TotalLines | GrandTotal | BuyerVATaxID   | DeliverToName           | DeliverToAddress | DeliverTo_BPartnerLocation_ID |
      | invoice                 | buyer                    | buyer_billLocation                | CO        | 100        | 100 EUR    | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1    | warehouseLocation             |
    And reload C_Tax and assert:
      | Identifier | Rate | IsTaxExempt | EN16931VATCategory | TypeOfDestCountry   |
      | taxFree    | 0    | true        | K                  | WITHIN_COUNTRY_AREA |

    # ── AC: printed invoice - final-destination section with the buyer's Dutch VAT ID; the exemption clause ──
    And the final destination printed on invoice invoice is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000010B01     |
    And the tax note printed on invoice invoice is "Steuerfreie innergemeinschaftliche Lieferung gemäß § 4 Nr. 1b i.V.m. § 6a UStG"

    # ── AC: e-invoice - BT-48 is the buyer's Dutch VAT ID; the deliver-to party carries the destination incl. the country (BT-80) ──
    When the CII e-invoice "originalCii" is generated for invoice "invoice"
    Then the CII e-invoice "originalCii" passes the EN 16931 validation
    And the CII e-invoice "originalCii" carries:
      | BuyerVATaxID   | DeliverToName           | DeliverToAddress1 | DeliverToCity | DeliverToPostal | DeliverToCountry |
      | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1     | Rotterdam     | 3011AA          | NL               |

    # ── AC: the delivery address gets another VAT ID and another address after completion; the issued invoice does not change ──
    When metasfresh contains C_Location:
      | C_Location_ID.Identifier | CountryCode | OPT.Address1    | OPT.Postal | OPT.City  |
      | editedLocation           | NL          | Nieuwestraat 99 | 3012BB     | Amsterdam |
    And update C_BPartner_Location:
      | C_BPartner_Location_ID | VATaxID        | C_Location_ID  |
      | warehouseLocation      | NL100000046B01 | editedLocation |
    And the CII e-invoice "reexportedCii" is generated for invoice "invoice"
    Then the CII e-invoice "reexportedCii" is identical to the CII e-invoice "originalCii"
    And validate created invoices
      | C_Invoice_ID.Identifier | BuyerVATaxID   | DeliverToName           | DeliverToAddress |
      | invoice                 | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1    |
    And the final destination printed on invoice invoice is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000010B01     |
    And the tax note printed on invoice invoice is "Steuerfreie innergemeinschaftliche Lieferung gemäß § 4 Nr. 1b i.V.m. § 6a UStG"

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC2
  Scenario: A German handover (Übergabe) on the order changes neither the invoice data nor the e-invoice
    Given metasfresh contains C_BPartners without locations:
      | Identifier      | Name               | M_PricingSystem_ID | OPT.IsCustomer |
      | handoverPartner | Test Logistik GmbH | ps_1               | Y              |
    And metasfresh contains C_BPartner_Locations:
      | Identifier        | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | VATaxID        | OPT.Name                    |
      | warehouseLocation | 4077777000203 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | NL100000010B01 | Cold Store NL - for Buyer A |
      | handoverLocation  | 4088888000203 | handoverPartner          | false        | false        | DE           | Duisburg  | 47051  | Übergabeweg 7 |                |                             |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | HandOver_Partner_ID | HandOver_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order      | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation        | handoverPartner     | handoverLocation     | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    # the buyer's order carries the German handover partner and address next to the deviating Dutch delivery address
    And validate the created orders
      | Identifier | C_BPartner_ID | C_BPartner_Location_ID | IsDropShip | DropShip_BPartner_ID | DropShip_Location_ID | IsUseHandOver_Location | HandOver_Partner_ID | HandOver_Location_ID |
      | order      | buyer         | buyer_billLocation     | true       | warehouseOperator    | warehouseLocation    | true                   | handoverPartner     | handoverLocation     |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment              | shipmentSchedule                 | D                 | Y                  |

    # ── The handover leaves the delivery untouched: the goods still go to the buyer's address at the warehouse ──
    And validate the created shipments
      | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | processed | DocStatus |
      | shipment              | warehouseOperator        | warehouseLocation                 | true      | CO        |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate                  | orderLine                 | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidate                  | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidate                  | invoice                 | IP        |
    And the invoice identified by invoice is completed

    # same expectations as the scenario without a handover
    Then validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID | Processed |
      | invoiceLine                 | invoice                 | product                 | 10          | taxFree  | true      |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus | TotalLines | GrandTotal | BuyerVATaxID   | DeliverToName           | DeliverToAddress | DeliverTo_BPartnerLocation_ID |
      | invoice                 | buyer                    | buyer_billLocation                | CO        | 100        | 100 EUR    | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1    | warehouseLocation             |
    And the final destination printed on invoice invoice is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000010B01     |
    When the CII e-invoice "cii" is generated for invoice "invoice"
    Then the CII e-invoice "cii" passes the EN 16931 validation
    And the CII e-invoice "cii" carries:
      | BuyerVATaxID   | DeliverToName           | DeliverToAddress1 | DeliverToCity | DeliverToPostal | DeliverToCountry |
      | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1     | Rotterdam     | 3011AA          | NL               |

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC3
  Scenario: Domestic delivery - no snapshot, no destination section, the e-invoice keeps the buyer's header VAT ID and has no deliver-to party
    Given metasfresh contains C_BPartner_Locations:
      | Identifier         | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City    | Postal | Address1   |
      | buyer_shipLocation | 4088888000303 | buyer                    | true         | false        | DE           | Hamburg | 20095  | Lagerweg 3 |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.Bill_Location_ID.Identifier | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order      | true    | buyer         | buyer_shipLocation     | buyer_billLocation              | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment              | shipmentSchedule                 | D                 | Y                  |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate                  | orderLine                 | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidate                  | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidate                  | invoice                 | IP        |
    And the invoice identified by invoice is completed

    Then validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID | Processed |
      | invoiceLine                 | invoice                 | product                 | 10          | tax19    | true      |
    And validate created invoices
      | C_Invoice_ID.Identifier | DocStatus | BuyerVATaxID | DeliverToName | DeliverToAddress | DeliverTo_BPartnerLocation_ID |
      | invoice                 | CO        | null         | null          | null             | null                          |
    And the printed invoice invoice has no final destination section
    When the CII e-invoice "cii" is generated for invoice "invoice"
    Then the CII e-invoice "cii" passes the EN 16931 validation
    And the CII e-invoice "cii" carries:
      | BuyerVATaxID | DeliverToName | DeliverToAddress1 | DeliverToCity | DeliverToPostal | DeliverToCountry |
      | DE100000016  | null          | null              | null          | null            | null             |

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC4
  Scenario: Delivery address without a VAT ID of its own - completing the invoice is refused, the operator's own VAT ID is not presented as the buyer's
    Given metasfresh contains C_BPartner_Locations:
      | Identifier        | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | OPT.Name                    |
      | warehouseLocation | 4077777000403 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | Cold Store NL - for Buyer A |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order      | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation        | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment              | shipmentSchedule                 | D                 | Y                  |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate                  | orderLine                 | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidate                  | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidate                  | invoice                 | IP        |
    # the tax-free tax applied, because tax determination falls back to the operator's header VAT ID
    Then validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID |
      | invoiceLine                 | invoice                 | product                 | 10          | taxFree  |
    And the invoice identified by invoice cannot be completed because of error code C_Invoice_BuyerVATaxIDMissing

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC6
  Scenario: Organization switch off - a delivery address without a VAT ID of its own does not block completing the invoice, and no buyer VAT ID is snapshotted
    Given metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Value     | Name           | IsBuyerVATaxIDRequiredOnDelivery |
      | sellerOrg            | BVDSELLER | Seller Org BVD | false                            |
    # the guard in snapshotAndGuard runs before the ZUGFeRD gate, so only the switch decides here; a ZUGFeRD recipient additionally needs the destination country (BR-IC-12) from the snapshot, so the switched-off case is a plain invoice recipient
    And update C_BPartner:
      | Identifier | IsEInvoiceRecipeint |
      | buyer      | N                   |
    And metasfresh contains C_BPartner_Locations:
      | Identifier        | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | OPT.Name                    |
      | warehouseLocation | 4077777000403 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | Cold Store NL - for Buyer A |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order      | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation        | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment              | shipmentSchedule                 | D                 | Y                  |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate                  | orderLine                 | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidate                  | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidate                  | invoice                 | IP        |
    # the tax-free tax applied, because tax determination falls back to the operator's header VAT ID
    Then validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID |
      | invoiceLine                 | invoice                 | product                 | 10          | taxFree  |
    And the invoice identified by invoice is completed
    Then validate created invoices
      | C_Invoice_ID.Identifier | DocStatus | BuyerVATaxID | DeliverToName | DeliverToAddress |
      | invoice                 | CO        | null         | null          | null             |

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC7
  Scenario: One order line delivered in two partial shipments and invoiced together - the invoice line combines both shipments and still carries the buyer's Dutch VAT ID and the destination
    # invoice the shipments of one order line in one invoice line (instead of one invoice line per shipment); restored after the scenario
    Given update C_ILCandHandler:
      | TableName   | IsAllowDifferentShipmentsInSameInvoiceLine |
      | C_OrderLine | true                                       |
    And metasfresh contains C_BPartner_Locations:
      | Identifier        | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | VATaxID        | OPT.Name                    |
      | warehouseLocation | 4077777000703 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | NL100000010B01 | Cold Store NL - for Buyer A |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order      | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation        | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |

    # first partial delivery: 4 of 10
    And update shipment schedules
      | M_ShipmentSchedule_ID | QtyToDeliver_Override |
      | shipmentSchedule      | 4                     |
    And after not more than 60s, shipment schedule is recomputed
      | M_ShipmentSchedule_ID |
      | shipmentSchedule      |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment1             | shipmentSchedule                 | D                 | Y                  |

    # second partial delivery: the remaining 6
    And update shipment schedules
      | M_ShipmentSchedule_ID | QtyToDeliver_Override |
      | shipmentSchedule      | 6                     |
    And after not more than 60s, shipment schedule is recomputed
      | M_ShipmentSchedule_ID |
      | shipmentSchedule      |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment1, shipment2  | shipmentSchedule                 | D                 | Y                  |
    And validate the created shipment lines
      | M_InOutLine_ID | M_InOut_ID | M_Product_ID | MovementQty |
      | shipmentLine1  | shipment1  | product      | 4           |
      | shipmentLine2  | shipment2  | product      | 6           |

    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate                  | orderLine                 | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidate                  | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidate                  | invoice                 | IP        |
    And the invoice identified by invoice is completed

    # exactly one invoice line for both shipments: it has no shipment line of its own and is linked to them by its two material matches
    Then validate invoice lines for invoice:
      | M_Product_ID | QtyInvoiced | M_InOutLine_ID | C_Tax_ID | Processed |
      | product      | 10          | null           | taxFree  | true      |
    And validate created invoice lines
      | C_InvoiceLine_ID | C_Invoice_ID | M_Product_ID | QtyInvoiced |
      | invoiceLine      | invoice      | product      | 10          |
    And M_MatchInv are found
      | M_MatchInv_ID | C_InvoiceLine_ID | M_InOutLine_ID |
      | matchInv1     | invoiceLine      | shipmentLine1  |
      | matchInv2     | invoiceLine      | shipmentLine2  |
    And validate created invoices
      | C_Invoice_ID.Identifier | DocStatus | GrandTotal | BuyerVATaxID   | DeliverToName           | DeliverToAddress | DeliverTo_BPartnerLocation_ID |
      | invoice                 | CO        | 100 EUR    | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1    | warehouseLocation             |
    And the final destination printed on invoice invoice is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000010B01     |
    When the CII e-invoice "cii" is generated for invoice "invoice"
    Then the CII e-invoice "cii" passes the EN 16931 validation
    And the CII e-invoice "cii" carries:
      | BuyerVATaxID   | DeliverToName           | DeliverToAddress1 | DeliverToCity | DeliverToPostal | DeliverToCountry |
      | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1     | Rotterdam     | 3011AA          | NL               |

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC9
  Scenario: Alternative route - the warehouse operator places the order and the buyer is the bill-to partner; invoice carries the buyer's Dutch VAT ID and the destination; later master-data edits change nothing
    Given metasfresh contains C_BPartner_Locations:
      | Identifier        | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | VATaxID        | OPT.Name                    |
      | warehouseLocation | 4077777000903 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | NL100000010B01 | Cold Store NL - for Buyer A |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID     | C_BPartner_Location_ID | OPT.Bill_Location_ID.Identifier | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order      | true    | warehouseOperator | warehouseLocation      | buyer_billLocation              | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine  | order      | product      | 10         |
    And the order identified by order is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment              | shipmentSchedule                 | D                 | Y                  |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate                  | orderLine                 | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidate                  | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidate                  | invoice                 | IP        |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus |
      | invoice                 | buyer                    | buyer_billLocation                | IP        |
    And the invoice identified by invoice is completed

    # ── AC: 0 % tax-free supply, billed to the German buyer; the snapshot holds the buyer's Dutch VAT ID (not the operator's) and the destination ──
    Then validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID | Processed |
      | invoiceLine                 | invoice                 | product                 | 10          | taxFree  | true      |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus | TotalLines | GrandTotal | BuyerVATaxID   | DeliverToName           | DeliverToAddress | DeliverTo_BPartnerLocation_ID |
      | invoice                 | buyer                    | buyer_billLocation                | CO        | 100        | 100 EUR    | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1    | warehouseLocation             |
    And reload C_Tax and assert:
      | Identifier | Rate | IsTaxExempt | EN16931VATCategory | TypeOfDestCountry   |
      | taxFree    | 0    | true        | K                  | WITHIN_COUNTRY_AREA |

    # ── AC: printed invoice - final-destination section with the buyer's Dutch VAT ID; the exemption clause ──
    And the final destination printed on invoice invoice is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000010B01     |
    And the tax note printed on invoice invoice is "Steuerfreie innergemeinschaftliche Lieferung gemäß § 4 Nr. 1b i.V.m. § 6a UStG"

    # ── AC: e-invoice - BT-48 is the buyer's Dutch VAT ID; the deliver-to party carries the destination incl. the country (BT-80) ──
    When the CII e-invoice "originalCii" is generated for invoice "invoice"
    Then the CII e-invoice "originalCii" passes the EN 16931 validation
    And the CII e-invoice "originalCii" carries:
      | BuyerVATaxID   | DeliverToName           | DeliverToAddress1 | DeliverToCity | DeliverToPostal | DeliverToCountry |
      | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1     | Rotterdam     | 3011AA          | NL               |

    # ── AC: the delivery address gets another VAT ID and another address after completion; the issued invoice does not change ──
    When metasfresh contains C_Location:
      | C_Location_ID.Identifier | CountryCode | OPT.Address1    | OPT.Postal | OPT.City  |
      | editedLocation           | NL          | Nieuwestraat 99 | 3012BB     | Amsterdam |
    And update C_BPartner_Location:
      | C_BPartner_Location_ID | VATaxID        | C_Location_ID  |
      | warehouseLocation      | NL100000046B01 | editedLocation |
    And the CII e-invoice "reexportedCii" is generated for invoice "invoice"
    Then the CII e-invoice "reexportedCii" is identical to the CII e-invoice "originalCii"
    And validate created invoices
      | C_Invoice_ID.Identifier | BuyerVATaxID   | DeliverToName           | DeliverToAddress |
      | invoice                 | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1    |
    And the final destination printed on invoice invoice is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000010B01     |
    And the tax note printed on invoice invoice is "Steuerfreie innergemeinschaftliche Lieferung gemäß § 4 Nr. 1b i.V.m. § 6a UStG"

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC10
  Scenario: Shared warehouse - two buyers order with a deviating delivery address to their own address at the same Dutch cold store; each invoice carries its own buyer's Dutch VAT ID
    # buyer A (Test Buyer A GmbH, identifier buyer) comes from the Background; buyer B is a second German buyer with its own German and Dutch VAT ID
    Given metasfresh contains C_BPartners without locations:
      | Identifier | Name              | M_PricingSystem_ID | OPT.IsCustomer | VATaxID     | IsEInvoiceRecipeint | EInvoiceType | EInvoice_BuyerReference | OPT.AD_Language | OPT.InvoiceRule |
      | buyerB     | Test Buyer B GmbH | ps_1               | Y              | DE100000024 | Y                   | Z            | 991-5432154321-08       | de_DE           | D               |
    And metasfresh contains C_BPartner_Locations:
      | Identifier          | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City   | Postal | Address1       |
      | buyerB_billLocation | 4088888000110 | buyerB                   | false        | true         | DE           | Bremen | 28195  | Beispielweg 12 |
    # the ONE warehouse partner holds one delivery address per buyer, each with that buyer's Dutch VAT ID (distinct GLNs)
    And metasfresh contains C_BPartner_Locations:
      | Identifier         | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | VATaxID        | OPT.Name                    |
      | warehouseLocationA | 4077777001003 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | NL100000010B01 | Cold Store NL - for Buyer A |
      | warehouseLocationB | 4077777001103 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | NL100000058B01 | Cold Store NL - for Buyer B |

    # ── Buyer A orders with a deviating delivery address to its warehouse address ──
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | orderA     | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocationA       | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLineA | orderA     | product      | 10         |
    And the order identified by orderA is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier        | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentScheduleA | orderLineA                | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipmentA             | shipmentScheduleA                | D                 | Y                  |
    And validate the created shipments
      | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | processed | DocStatus |
      | shipmentA             | warehouseOperator        | warehouseLocationA                | true      | CO        |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidateA                 | orderLineA                | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidateA                 | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidateA                 | invoiceA                | IP        |
    And the invoice identified by invoiceA is completed

    # ── Buyer B orders with a deviating delivery address to its own address at the same warehouse ──
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | orderB     | true    | buyerB        | buyerB_billLocation    | true           | warehouseOperator        | warehouseLocationB       | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLineB | orderB     | product      | 10         |
    And the order identified by orderB is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier        | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentScheduleB | orderLineB                | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipmentB             | shipmentScheduleB                | D                 | Y                  |
    And validate the created shipments
      | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | processed | DocStatus |
      | shipmentB             | warehouseOperator        | warehouseLocationB                | true      | CO        |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidateB                 | orderLineB                | 10           |
    When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier | IsCompleteInvoices |
      | invoiceCandidateB                 | N                  |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier | C_Invoice_ID.Identifier | DocStatus |
      | invoiceCandidateB                 | invoiceB                | IP        |
    And the invoice identified by invoiceB is completed

    # ── AC buyer A: billed to its German address, 0 % tax-free, its own Dutch VAT ID, its warehouse address ──
    Then validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID | Processed |
      | invoiceLineA                | invoiceA                | product                 | 10          | taxFree  | true      |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus | TotalLines | GrandTotal | BuyerVATaxID   | DeliverToName           | DeliverToAddress | DeliverTo_BPartnerLocation_ID |
      | invoiceA                | buyer                    | buyer_billLocation                | CO        | 100        | 100 EUR    | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1    | warehouseLocationA            |
    And the final destination printed on invoice invoiceA is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000010B01     |
    And the tax note printed on invoice invoiceA is "Steuerfreie innergemeinschaftliche Lieferung gemäß § 4 Nr. 1b i.V.m. § 6a UStG"

    # ── AC buyer B: billed to its own German address, 0 % tax-free, ITS Dutch VAT ID (not buyer A's), its warehouse address ──
    And validate created invoice lines
      | C_InvoiceLine_ID.Identifier | C_Invoice_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | C_Tax_ID | Processed |
      | invoiceLineB                | invoiceB                | product                 | 10          | taxFree  | true      |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus | TotalLines | GrandTotal | BuyerVATaxID   | DeliverToName           | DeliverToAddress | DeliverTo_BPartnerLocation_ID |
      | invoiceB                | buyerB                   | buyerB_billLocation               | CO        | 100        | 100 EUR    | NL100000058B01 | Test Cold Store NL B.V. | Havenstraat 1    | warehouseLocationB            |
    And the final destination printed on invoice invoiceB is:
      | DestinationName         | DestinationAddress | DestinationVATaxID |
      | Test Cold Store NL B.V. | Havenstraat 1      | NL100000058B01     |
    And the tax note printed on invoice invoiceB is "Steuerfreie innergemeinschaftliche Lieferung gemäß § 4 Nr. 1b i.V.m. § 6a UStG"

    # ── AC e-invoices: BT-48 is each buyer's own Dutch VAT ID; deliver-to is the shared warehouse ──
    When the CII e-invoice "ciiA" is generated for invoice "invoiceA"
    Then the CII e-invoice "ciiA" passes the EN 16931 validation
    And the CII e-invoice "ciiA" carries:
      | BuyerVATaxID   | DeliverToName           | DeliverToAddress1 | DeliverToCity | DeliverToPostal | DeliverToCountry |
      | NL100000010B01 | Test Cold Store NL B.V. | Havenstraat 1     | Rotterdam     | 3011AA          | NL               |
    When the CII e-invoice "ciiB" is generated for invoice "invoiceB"
    Then the CII e-invoice "ciiB" passes the EN 16931 validation
    And the CII e-invoice "ciiB" carries:
      | BuyerVATaxID   | DeliverToName           | DeliverToAddress1 | DeliverToCity | DeliverToPostal | DeliverToCountry |
      | NL100000058B01 | Test Cold Store NL B.V. | Havenstraat 1     | Rotterdam     | 3011AA          | NL               |

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC11
  Scenario: Invoice aggregation - shipments of the same buyer to delivery addresses with different buyer VAT IDs never end up on the same invoice; the same buyer VAT ID on two delivery addresses gives one invoice
    # two delivery addresses at the warehouse carry the buyer's VAT ID NL100000010B01; a third one carries another buyer VAT ID (e.g. master data changed meanwhile)
    Given metasfresh contains C_BPartner_Locations:
      | Identifier         | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City      | Postal | Address1      | VATaxID        | OPT.Name                      |
      | warehouseLocation1 | 4077777001203 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AA | Havenstraat 1 | NL100000010B01 | Cold Store NL - for Buyer A   |
      | warehouseLocation2 | 4077777001303 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AB | Havenstraat 3 | NL100000010B01 | Cold Store NL - for Buyer A 2 |
      | warehouseLocation3 | 4077777001403 | warehouseOperator        | true         | false        | NL           | Rotterdam | 3011AC | Havenstraat 5 | NL100000058B01 | Cold Store NL - other VAT ID  |

    # ── Three orders of the same buyer with a deviating delivery address, each shipped ──
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order1     | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation1       | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine1 | order1     | product      | 10         |
    And the order identified by order1 is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier        | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule1 | orderLine1                | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment1             | shipmentSchedule1                | D                 | Y                  |
    And validate the created shipments
      | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | processed | DocStatus |
      | shipment1             | warehouseOperator        | warehouseLocation1                | true      | CO        |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate1                 | orderLine1                | 10           |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order2     | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation2       | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine2 | order2     | product      | 10         |
    And the order identified by order2 is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier        | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule2 | orderLine2                | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment2             | shipmentSchedule2                | D                 | Y                  |
    And validate the created shipments
      | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | processed | DocStatus |
      | shipment2             | warehouseOperator        | warehouseLocation2                | true      | CO        |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate2                 | orderLine2                | 10           |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID | C_BPartner_Location_ID | OPT.IsDropShip | OPT.DropShip_BPartner_ID | OPT.DropShip_Location_ID | AD_Org_ID | M_Warehouse_ID | DateOrdered | DeliveryRule | PreparationDate      |
      | order3     | true    | buyer         | buyer_billLocation     | true           | warehouseOperator        | warehouseLocation3       | sellerOrg | warehouse      | 2024-05-10  | F            | 2024-05-09T21:00:00Z |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID | M_Product_ID | QtyEntered |
      | orderLine3 | order3     | product      | 10         |
    And the order identified by order3 is completed
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier        | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule3 | orderLine3                | N             |
    And shipment is generated for the following shipment schedule
      | M_InOut_ID.Identifier | M_ShipmentSchedule_ID.Identifier | quantityTypeToUse | isCompleteShipment |
      | shipment3             | shipmentSchedule3                | D                 | Y                  |
    And validate the created shipments
      | M_InOut_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | processed | DocStatus |
      | shipment3             | warehouseOperator        | warehouseLocation3                | true      | CO        |
    And after not more than 60s, C_Invoice_Candidate are found:
      | C_Invoice_Candidate_ID.Identifier | C_OrderLine_ID.Identifier | QtyToInvoice |
      | invoiceCandidate3                 | orderLine3                | 10           |

    # ── The three invoice candidates are invoiced together ──
    When process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID.Identifier |
      | invoiceCandidate1                 |
      | invoiceCandidate2                 |
      | invoiceCandidate3                 |

    # ── AC: same buyer VAT ID -> one invoice (two delivery addresses); other buyer VAT ID -> its own invoice ──
    Then after not more than 60s, C_Invoice are found:
      | C_Invoice_Candidate_ID.Identifier    | C_Invoice_ID.Identifier |
      | invoiceCandidate1, invoiceCandidate2 | invoiceSameVATaxID      |
      | invoiceCandidate3                    | invoiceOtherVATaxID     |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | DocStatus | TotalLines | GrandTotal | BuyerVATaxID   |
      | invoiceSameVATaxID      | buyer                    | buyer_billLocation                | CO        | 200        | 200 EUR    | NL100000010B01 |
      | invoiceOtherVATaxID     | buyer                    | buyer_billLocation                | CO        | 100        | 100 EUR    | NL100000058B01 |

  # ################################################################################################
  # ################################################################################################
  # ################################################################################################

  @Id:S32533_TC5
  Scenario: Master-data integrity - every preloaded tax of EN 16931 category K is a tax-exempt tax for deliveries within the country area
    Then every active C_Tax of EN16931 VAT category K that existed before the test run is tax-exempt and within the country area
