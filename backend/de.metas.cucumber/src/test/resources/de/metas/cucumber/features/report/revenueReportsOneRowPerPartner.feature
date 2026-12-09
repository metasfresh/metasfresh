@from:cucumber
@allure.label.epic:E0220_Financial
@allure.label.feature:F00969_Umsatzliste_Jasper
@allure.label.feature:F00969.2_Umsatzreport_Jasper
@allure.label.feature:F00969.3_Umsatzreport_Geschaeftspartner_Jasper
@allure.label.feature:F00969.4_Umsatzreport_Geschaeftspartner_mit_Menge_Jasper
@ghActions:run_on_executor7
Feature: Revenue reports list one row per billing partner
  Invoices of one billing partner with and without a sales order fall into one row; a real separate recipient
  (drop-ship partner, other order partner) keeps its own row "Partner (Recipient)".

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    # a Wednesday, ISO week 28
    And metasfresh has date and time 2026-07-08T09:00:00+02:00[Europe/Berlin]
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And set sys config boolean value false for sys config AUTO_SHIP_AND_INVOICE
    And documents are accounted immediately

    # the price list currency is the currency of the accounting schema (CHF), so that the reports' accounted amounts equal the invoiced amounts
    And metasfresh contains M_Product_Categories:
      | Identifier |
      | category   |
    And metasfresh contains M_Products:
      | Identifier | OPT.M_Product_Category_ID.Identifier | REST.Context.Value |
      | productX   | category                             | productXValue      |
    And metasfresh contains M_PricingSystems
      | Identifier |
      | ps         |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID.Identifier | OPT.C_Country.CountryCode | C_Currency.ISO_Code | SOTrx | IsTaxIncluded | PricePrecision |
      | pl_so      | ps                            | DE                        | CHF                 | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier | M_PriceList_ID.Identifier | ValidFrom  |
      | plv_so     | pl_so                     | 2026-07-01 |
    And metasfresh contains M_ProductPrices
      | Identifier | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_x       | plv_so                            | productX                | 10.00    | PCE               | Normal                        |
    And metasfresh contains C_BP_Groups:
      | Identifier |
      | grpRevenue |
    And metasfresh contains C_BPartners:
      | Identifier | OPT.IsCustomer | M_PricingSystem_ID.Identifier | C_BP_Group_ID.Identifier | REST.Context.Value |
      | billP      | Y              | ps                            | grpRevenue               | billPValue         |
    And metasfresh contains C_BPartners:
      | Identifier | OPT.IsCustomer | M_PricingSystem_ID.Identifier |
      | orderO     | Y              | ps                            |
      | dropD      | Y              | ps                            |

  @Id:S34170_TC1
  Scenario: TC1-TC6: one row per billing partner for invoices with and without a sales order; separate recipients keep their rows
    # ---- invoice A: sales order of billP, 2 x 10.00 = 20.00
    Given metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered |
      | orderA     | true    | billP                    | 2026-07-08  |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered |
      | olA        | orderA                | productX                | 2          |
    And the order identified by orderA is completed
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | olA            | icA                    |
    And update invoice candidates
      | C_Invoice_Candidate_ID | OPT.InvoiceRule_Override |
      | icA                    | I                        |
    And process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID |
      | icA                    |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID.Identifier | C_Invoice_Candidate_ID.Identifier |
      | invA                    | icA                               |

    # ---- invoice B: invoice candidate of billP without a sales order, 3 x 10.00 = 30.00
    When a 'POST' request with the below payload is sent to the metasfresh REST-API 'api/v2/invoices/createCandidates' and fulfills with '200' status code
      """
      {
        "items": [
          {
            "orgCode": "001",
            "externalHeaderId": "@billPValue@_H",
            "externalLineId": "@billPValue@_L1",
            "billPartnerIdentifier": "val-@billPValue@",
            "productIdentifier": "val-@productXValue@",
            "dateOrdered": "2026-07-08",
            "qtyOrdered": 3,
            "qtyDelivered": 3,
            "uomCode": "PCE",
            "invoiceRuleOverride": "Immediate",
            "soTrx": "SALES",
            "paymentTerm": "val-sofort"
          }
        ]
      }
      """
    And after not more than 60s, locate C_Invoice_Candidates by externalHeaderId
      | C_Invoice_Candidate_ID.Identifier | ExternalHeaderId |
      | icB                               | @billPValue@_H   |
    # until the REST API sets the price UOM on new invoice candidates, set it here so that the invoice books 3 x 10.00
    And update C_Invoice_Candidate by plain SQL, without interceptors or recompute:
      | C_Invoice_Candidate_ID.Identifier | OPT.Price_UOM_ID |
      | icB                               | PCE              |
    And process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID |
      | icB                    |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID.Identifier | C_Invoice_Candidate_ID.Identifier |
      | invB                    | icB                               |

    # ---- invoice C: drop-ship order of billP to dropD, 5 x 10.00 = 50.00
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.IsDropShip | DropShip_BPartner_ID | DropShip_Location_ID |
      | orderC     | true    | billP                    | 2026-07-08  | true           | dropD                | dropD                |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered |
      | olC        | orderC                | productX                | 5          |
    And the order identified by orderC is completed
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | olC            | icC                    |
    And update invoice candidates
      | C_Invoice_Candidate_ID | OPT.InvoiceRule_Override |
      | icC                    | I                        |
    And process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID |
      | icC                    |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID.Identifier | C_Invoice_Candidate_ID.Identifier |
      | invC                    | icC                               |

    # ---- invoice E: order placed by orderO, billed to billP, 7 x 10.00 = 70.00
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | OPT.C_BPartner_Location_ID.Identifier | DateOrdered | OPT.Bill_Location_ID.Identifier |
      | orderE     | true    | orderO                   | orderO                                | 2026-07-08  | billP                           |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered |
      | olE        | orderE                | productX                | 7          |
    And the order identified by orderE is completed
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | olE            | icE                    |
    And update invoice candidates
      | C_Invoice_Candidate_ID | OPT.InvoiceRule_Override |
      | icE                    | I                        |
    And process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
      | C_Invoice_Candidate_ID |
      | icE                    |
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID.Identifier | C_Invoice_Candidate_ID.Identifier |
      | invE                    | icE                               |

    # ---- postings (the reports read Fact_Acct)
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Account_ID | C_BPartner_ID | Record_ID | M_Product_ID |
      | P_Revenue_Acct        |             | 20 CHF      |            | billP         | invA      | productX     |
      | *                     |             |             |            |               | invA      |              |
    And Fact_Acct records are matching
      | AccountConceptualName | AmtSourceDr | AmtSourceCr | Account_ID | C_BPartner_ID | Record_ID | M_Product_ID |
      | P_Revenue_Acct        |             | 70 CHF      |            | billP         | invE      | productX     |
      | *                     |             |             |            |               | invE      |              |

    # ---- TC1, TC5, TC6: Umsatzreport (nach Merkmalen), filtered by partner
    Then report.umsatzreport_report_sub for the period of invoice "invA", partner "billP", partner group "-" returns:
      | C_BPartner_ID | Recipient_BPartner_ID | SamePeriodSum |
      | billP         |                       | 50            |
      | billP         | dropD                 | 50            |
      | billP         | orderO                | 70            |
    # ---- TC1: filtered by partner group
    And report.umsatzreport_report_sub for the period of invoice "invA", partner "-", partner group "grpRevenue" returns:
      | C_BPartner_ID | Recipient_BPartner_ID | SamePeriodSum |
      | billP         |                       | 50            |
      | billP         | dropD                 | 50            |
      | billP         | orderO                | 70            |
    # ---- TC1: unfiltered list
    And report.umsatzreport_report_sub for the period of invoice "invA", partner "-", partner group "-" returns:
      | C_BPartner_ID | Recipient_BPartner_ID | SamePeriodSum |
      | billP         |                       | 50            |
      | billP         | dropD                 | 50            |
      | billP         | orderO                | 70            |
    # ---- TC2, TC5, TC6: Umsatzreport Geschaeftspartner (UnionOrder 1 = per product, 2 = per category, 3 = per label)
    And report.umsatzliste_bpartner_report for the month of invoice "invA", partner "billP" returns:
      | C_BPartner_ID | Recipient_BPartner_ID | M_Product_ID | SamePeriodSum | SamePeriodQtySum | UnionOrder |
      | billP         |                       | productX     | 50            | 5                | 1          |
      | billP         | dropD                 | productX     | 50            | 5                | 1          |
      | billP         | orderO                | productX     | 70            | 7                | 1          |
      | billP         |                       |              | 50            | 5                | 2          |
      | billP         | dropD                 |              | 50            | 5                | 2          |
      | billP         | orderO                |              | 70            | 7                | 2          |
      | billP         |                       |              | 50            | 5                | 3          |
      | billP         | dropD                 |              | 50            | 5                | 3          |
      | billP         | orderO                |              | 70            | 7                | 3          |
    # ---- TC3, TC5: Umsatzreport Woche
    And report.umsatzreport_week_report_sub for the week of invoice "invA" returns:
      | C_BPartner_ID | Recipient_BPartner_ID | base_week_sum |
      | billP         |                       | 50            |
      | billP         | dropD                 | 50            |
      | billP         | orderO                | 70            |
    # ---- TC4, TC5: Umsatzliste details (separate recipient column)
    And report.umsatzliste_report_details for the month of invoice "invA", partner "billP" returns:
      | C_BPartner_ID | Recipient_BPartner_ID | TotalInvoiced | delivery_bp_name |
      | billP         |                       | 50            |                  |
      | billP         | dropD                 | 50            | dropD            |
      | billP         | orderO                | 70            | orderO           |
