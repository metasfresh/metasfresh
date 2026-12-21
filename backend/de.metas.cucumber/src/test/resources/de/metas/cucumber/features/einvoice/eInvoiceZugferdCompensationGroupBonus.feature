@from:cucumber
@allure.label.epic:E0340_Invoicing
@allure.label.feature:F00751_eInvoicing_Germany
@ghActions:run_on_executor4
Feature: ZUGFeRD e-invoice of an invoice with a compensation-group bonus line (qty 1 x negative price) completes
## F00751: E-Invoicing
  A contract compensation-group discount reaches the invoice as a line with quantity 1 and a NEGATIVE unit price
  (reference case: 1 x -3,84). EN 16931 rule BR-27 forbids a negative item net price (BT-146), so before the fix the
  CII generation threw while the invoice was completed and the whole invoicing run failed
  ("N Rechnungskandidat(en) konnten nicht fakturiert werden"). The e-invoice must carry such a line as quantity -1 x
  price +3,84 (BT-129 = -QtyInvoiced, BT-146 >= 0), with BT-131 (line net) and every document total unchanged.
  Customer case replicated here: the user ships the order and runs "Create invoices" on the invoice candidates
  of the shipment; the invoice is completed and its ZUGFeRD PDF is emailed from the billing mailbox.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    # the contract / invoicing fixture of the compensation-group features sets AUTO_SHIP_AND_INVOICE=false (no shipment/invoice
    # is created behind the scenario's back). SKIP_WP_PROCESSOR_FOR_AUTOMATION must be false here (like in eInvoiceZugferdEmail.feature):
    # with true the DocOutboundWorkpackageProcessor skips, so neither the invoice PDF archive nor the mail would be created.
    And set sys config boolean value false for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And set sys config boolean value false for sys config AUTO_SHIP_AND_INVOICE
    And set sys config boolean value true for sys config de.metas.report.jasper.IsMockReportService
    And metasfresh has date and time 2026-07-01T09:00:00+02:00[Europe/Berlin]

    # Enable the mock report service to return a valid PDF/A-3 fixture, so that ZugferdAssembler.embed() receives parseable PDF bytes.
    And set IsPdfA3Output for AD_Process with JasperReport containing:
      | JasperReport                |
      | de/metas/docs/sales/invoice |

    # ── BR-DE-conformant seller: a dedicated org whose org-bpartner has VAT id, address, contact and IBAN.
    #    The CII mapper resolves the seller from the invoice org's org-bpartner. ──
    And metasfresh contains AD_Org:
      | AD_Org_ID.Identifier | Value     | Name               |
      | sellerOrg            | ZFDSELLER | ZUGFeRD Seller Org |
    And metasfresh contains C_BPartners without locations:
      | Identifier    | Value | Name        | CompanyName | VATaxID     | AD_OrgBP_ID.Identifier |
      | seller_org_bp | zfd   | Muster GmbH | Muster GmbH | DE136695976 | sellerOrg              |
    And metasfresh contains C_BPartner_Locations:
      | Identifier      | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City   | Postal | Address1       |
      | seller_location | 4099999000002 | seller_org_bp            | true         | true         | DE           | Berlin | 10115  | Musterstraße 1 |
    And metasfresh contains AD_Users:
      | Identifier     | Name           | OPT.EMail                | OPT.Phone        | OPT.C_BPartner_ID.Identifier | OPT.C_BPartner_Location_ID.Identifier | IsDefaultContact |
      | seller_contact | Max Mustermann | max.mustermann@muster.de | +49 30 123456789 | seller_org_bp                | seller_location                       | Y                |
    And metasfresh contains C_BP_BankAccount
      | Identifier  | C_BPartner_ID | C_Currency_ID | IBAN                   |
      | seller_bank | seller_org_bp | EUR           | DE89370400440532013000 |
    And metasfresh contains AD_OrgInfo:
      | AD_OrgInfo_ID.Identifier | AD_Org_ID.Identifier | Org_BPartner_ID.Identifier | OrgBP_Location_ID.Identifier |
      | sellerOrgInfo            | sellerOrg            | seller_org_bp              | seller_location              |

    # ── Billing mailbox + routing of sales-invoice (ARI) mail to it; SMTP points at Mailpit via $env ──
    And metasfresh contains AD_MailBox:
      | AD_MailBox_ID.Identifier | EMail                    | SMTPHost$env   | SMTPPort$env   | IsSmtpAuthorization | UserName$env   | Password$env       |
      | billingMailbox           | billing@metasfresh.local | TEST_SMTP_HOST | TEST_SMTP_PORT | Y                   | TEST_SMTP_USER | TEST_SMTP_PASSWORD |
    And metasfresh contains AD_MailConfig:
      | AD_MailBox_ID.Identifier | DocBaseType | AD_Org_ID.Identifier |
      | billingMailbox           | ARI         | sellerOrg            |
    And AD_MailConfig routing for DocBaseType "ARI" is restricted to mailbox "billingMailbox"
    And update C_Doc_Outbound_Config IsAutoSendDocument:
      | TableName | IsAutoSendDocument |
      | C_Invoice | true               |

    # ── Products, reference case (net 640,00 Jonagold + 560 kg Gala Royal + 56 packaging EPS). The compensation-group
    #    discount applies to the products of goods_cat only. Not stocked: shipments need no inventory. ──
    And metasfresh contains M_Product_Category:
      | Identifier    | Name         | Value               |
      | goods_cat     | Ware         | WareZfdBonus        |
      | other_cat     | Weitere Ware | WeitereWareZfdBonus |
      | packaging_cat | Verpackung   | VerpackungZfdBonus  |
    And metasfresh contains M_Products:
      | Identifier   | OPT.M_Product_Category_ID.Identifier | OPT.IsStocked | X12DE355 | Name                |
      | jonagold     | goods_cat                            | false         | KGM      | Jonagold (kg)       |
      | galaRoyal    | other_cat                            | false         | KGM      | Gala Royal (kg)     |
      | packagingEps | packaging_cat                        | false         | PCE      | EPS 156 (packaging) |
      | bonusProduct | goods_cat                            | false         | PCE      | Bonus Verpackung    |
    And metasfresh contains M_PricingSystems
      | Identifier |
      | contractPS |
    And metasfresh contains M_PriceLists
      | Identifier | M_PricingSystem_ID.Identifier | OPT.C_Country.CountryCode | C_Currency.ISO_Code | Name       | SOTrx | IsTaxIncluded | PricePrecision |
      | contractPL | contractPS                    | DE                        | EUR                 | contractPL | true  | false         | 2              |
    And metasfresh contains M_PriceList_Versions
      | Identifier  | M_PriceList_ID.Identifier | Name        | ValidFrom  |
      | contractPLV | contractPL                | contractPLV | 2026-01-01 |
    # Unit prices: Jonagold 1,60 EUR/kg (400 kg = 640,00), Gala Royal 1,10 EUR/kg (560 kg = 616,00), EPS 2,50 EUR/Stk (56 = 140,00)
    And metasfresh contains M_ProductPrices
      | Identifier  | M_PriceList_Version_ID.Identifier | M_Product_ID.Identifier | PriceStd | C_UOM_ID.X12DE355 | C_TaxCategory_ID.InternalName |
      | pp_jonagold | contractPLV                       | jonagold                | 1.60     | KGM               | Normal                        |
      | pp_gala     | contractPLV                       | galaRoyal               | 1.10     | KGM               | Normal                        |
      | pp_eps      | contractPLV                       | packagingEps            | 2.50     | PCE               | Normal                        |
      | pp_bonus    | contractPLV                       | bonusProduct            | 1        | PCE               | Normal                        |
    # IC-generated invoices take their taxes from tax determination: this C_Tax carries the EN 16931 VAT category the CII mapper needs.
    And metasfresh contains C_Tax
      | Identifier | C_TaxCategory_ID.InternalName | Rate | EN16931VATCategory |
      | tax19      | Normal                        | 19   | S                  |
    And metasfresh contains C_PaymentTerm
      | Identifier  | NetDays |
      | paymentTerm | 0       |

    # ── The ZUGFeRD e-invoice recipient (EInvoiceType=Z; no fixed Name => a unique one per run, so the contract below cannot overlap a leftover one); invoice rule "after delivery": only what was shipped becomes invoiceable ──
    And metasfresh contains C_BPartners:
      | Identifier | M_PricingSystem_ID.Identifier | OPT.IsCustomer | OPT.InvoiceRule | IsEInvoiceRecipeint | EInvoiceType | EInvoice_BuyerReference | OPT.AD_Language |
      | buyer      | contractPS                    | Y              | D               | Y                   | Z            | 991-1234512345-06       | de_DE           |
    And metasfresh contains C_BPartner_Locations:
      | Identifier     | GLN           | C_BPartner_ID.Identifier | OPT.IsShipTo | OPT.IsBillTo | C_Country_ID | City    | Postal | Address1    | OPT.EMail                |
      | buyer_location | 4088888000003 | buyer                    | true         | true         | DE           | Hamburg | 20095  | Käuferweg 5 | einkauf-bonus@kaeufer.de |
    # The buyer contact carries NO EMail on purpose: AD_User_StepDef keys on email client-wide
    # (retrieveUserIdByEMail), so a fixed email would re-point a PRIOR run's AD_User that a completed
    # invoice still FK-references (aduser_cinvoice) on a reused DB. With no email it gets a unique
    # auto-generated Name and is created fresh each run; the invoice mail still resolves its recipient
    # from the bill-to location EMail above (InvoiceDocOutboundLogMailRecipientProvider.getMailTo).
    And metasfresh contains AD_Users:
      | Identifier | OPT.C_BPartner_ID.Identifier | OPT.C_BPartner_Location_ID.Identifier |
      | buyer_user | buyer                        | buyer_location                        |

    # ── Contract: compensation group "Bonus Verpackung 0,6 %" on the goods of goods_cat (Jonagold: 0,6 % of 640,00 = 3,84) ──
    And load C_DocType:
      | DocBaseType | DocSubType | C_DocType_ID      |
      | SOO         | SO         | docTypeSalesOrder |
    And metasfresh contains C_Flatrate_Transition:
      | Identifier   | TermDuration | TermDurationUnit | OPT.TermOfNotice | OPT.TermOfNoticeUnit | OPT.ExtensionType | OPT.EnsurePeriodsForYears |
      | zeroDurTrans | 0            | day              | 0                | day                  | EO                | 2026,2027                 |
    And metasfresh contains C_CompensationGroup_Schema:
      | Identifier  | Name                  | OPT.IsAdditive |
      | bonusSchema | Bonus Verpackung 0,6% | true           |
    And metasfresh contains C_CompensationGroup_SchemaLine:
      | Identifier      | C_CompensationGroup_Schema_ID.Identifier | M_Product_ID.Identifier | OPT.CompleteOrderDiscount | OPT.M_Product_Category_ID.Identifier |
      | bonusSchemaLine | bonusSchema                              | bonusProduct            | 0.6                       | goods_cat                            |
    And metasfresh contains C_CompensationGroup_ContractSettings:
      | Identifier    | Name                           | C_CompensationGroup_Schema_ID.Identifier |
      | bonusSettings | Bonus Verpackung 0,6% settings | bonusSchema                              |
    And metasfresh contains C_CompensationGroup_ContractSettings_DocType:
      | C_CompensationGroup_ContractSettings_ID.Identifier | C_DocType_ID.Identifier |
      | bonusSettings                                      | docTypeSalesOrder       |
    And metasfresh contains C_Flatrate_Conditions:
      | Identifier      | Name                             | Type_Conditions   | OPT.C_Flatrate_Transition_ID.Identifier | OPT.C_CompensationGroup_ContractSettings_ID.Identifier |
      | bonusConditions | Bonus Verpackung 0,6% conditions | CompensationGroup | zeroDurTrans                            | bonusSettings                                          |
    And metasfresh contains C_Flatrate_Terms:
      | Identifier | C_Flatrate_Conditions_ID.Identifier | Bill_BPartner_ID.Identifier | StartDate  | EndDate    | OPT.DocStatus | OPT.Processed |
      | bonusTerm  | bonusConditions                     | buyer                       | 2026-06-15 | 2026-12-31 | DR            | false         |
    And the C_Flatrate_Term identified by bonusTerm is completed

  @Id:S33642_TC1
  Scenario: The invoice of a shipped contract order with a bonus line (qty 1 x -3,84) completes and its ZUGFeRD e-invoice carries the bonus as qty -1 x +3,84
    Given load M_Warehouse:
      | M_Warehouse_ID.Identifier | Value        |
      | warehouseStd              | StdWarehouse |
    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | AD_Org_ID.Identifier | C_BPartner_ID.Identifier | C_BPartner_Location_ID.Identifier | AD_User_ID.Identifier | DateOrdered | OPT.M_Warehouse_ID.Identifier |
      | order      | true    | sellerOrg            | buyer                    | buyer_location                    | buyer_user            | 2026-07-01  | warehouseStd                  |
    And metasfresh contains C_OrderLines:
      | Identifier   | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.C_UOM_ID.X12DE355 |
      | ol_gala      | order                 | galaRoyal               | 560        | KGM                   |
      | ol_jonagold  | order                 | jonagold                | 400        | KGM                   |
      | ol_packaging | order                 | packagingEps            | 56         | PCE                   |
    And the order identified by order is completed

    # the compensation group of the contract adds the bonus line: 1 x -(0,6 % of 640,00)
    Then validate the created order lines
      | C_OrderLine_ID.Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyOrdered | OPT.IsGroupCompensationLine | price |
      | ol_bonus                  | order                 | bonusProduct            | 1          | true                        | -3.84 |
    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier   | C_OrderLine_ID.Identifier | IsToRecompute |
      | ss_gala      | ol_gala                   | N             |
      | ss_jonagold  | ol_jonagold               | N             |
      | ss_packaging | ol_packaging              | N             |
      | ss_bonus     | ol_bonus                  | N             |
    And 'generate shipments' process is invoked with QuantityType=D, IsCompleteShipments=true and IsShipToday=false
      | M_ShipmentSchedule_ID |
      | ss_gala               |
      | ss_jonagold           |
      | ss_packaging          |
      | ss_bonus              |
    And after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier |
      | ss_jonagold                      | shipment              |
    And after not more than 60s locate up2date invoice candidates by order line:
      | C_OrderLine_ID | C_Invoice_Candidate_ID |
      | ol_gala        | ic_gala                |
      | ol_jonagold    | ic_jonagold            |
      | ol_packaging   | ic_packaging           |
      | ol_bonus       | ic_bonus               |
    And after not more than 60s, C_Invoice_Candidates are not marked as 'to recompute'
      | C_Invoice_Candidate_ID |
      | ic_gala                |
      | ic_jonagold            |
      | ic_packaging           |
      | ic_bonus               |

    # the user runs "Create invoices" on the invoice candidates of the shipment
    And mailpit inbox is cleared
    When run the invoicing process for the invoice candidates opened from the shipment "shipment"
    Then the invoicing run succeeded
    And after not more than 60s, C_Invoice are found:
      | C_Invoice_ID.Identifier | C_Invoice_Candidate_ID.Identifier |
      | invoice                 | ic_jonagold                       |
    And validate created invoices
      | C_Invoice_ID.Identifier | C_BPartner_ID.Identifier | DocStatus |
      | invoice                 | buyer                    | CO        |
    And validate invoice lines for invoice:
      | C_InvoiceLine_ID.Identifier | M_Product_ID.Identifier | QtyInvoiced | LineNetAmt |
      | invoice_gala                | galaRoyal               | 560.000     | 616.00     |
      | invoice_jonagold            | jonagold                | 400.000     | 640.00     |
      | invoice_packaging           | packagingEps            | 56          | 140.00     |
      | invoice_bonus               | bonusProduct            | 1           | -3.84      |

    # the invoice PDF is emailed from the billing mailbox and carries the e-invoice
    And after not more than 60s validate C_Doc_Outbound_Log:
      | C_Doc_Outbound_Log_ID.Identifier | Record_ID.Identifier | AD_Table.Name | OPT.C_BPartner_ID.Identifier | OPT.DocBaseType | OPT.DocStatus |
      | invoiceOutboundLog               | invoice              | C_Invoice     | buyer                        | ARI             | CO            |
    And mailpit received an email from "billing@metasfresh.local" with the zugferd pdf of invoice "invoice"

    # embedded factur-x.xml: bonus line as qty -1 x +3,84 (BT-129/BT-146), BT-131 = -3,84, totals = the invoice's totals
    # (net 1.392,16 = 616,00 + 640,00 + 140,00 - 3,84)
    Then the e-invoice XML embedded in the zugferd pdf mailed from "billing@metasfresh.local" for invoice "invoice" has the negative-price line "invoice_bonus" as positive price times negative quantity and totals equal to the invoice
