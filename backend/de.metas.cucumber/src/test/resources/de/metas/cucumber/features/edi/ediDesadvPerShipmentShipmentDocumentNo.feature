@from:cucumber
@allure.label.epic:E0292_EDI
@allure.label.feature:F00353_EDI_DESADV
@ghActions:run_on_executor5
Feature: EDI DESADV per-shipment export carries the shipment delivery-note number

  # In per-shipment DESADV mode the export emits <ShipmentDocumentNo> and <shipment_documentno>.
  # Both must carry the shipment's own delivery-note number (M_InOut.DocumentNo).

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And set sys config boolean value true for sys config SKIP_WP_PROCESSOR_FOR_AUTOMATION
    And metasfresh has date and time 2021-04-16T13:30:13+01:00[Europe/Berlin]
    And metasfresh is configured for One-DESADV-Per-ORDERS

  #   Convenience Salat 250g
    And load M_Product:
      | Identifier        | OPT.M_Product_ID |
      | convenienceSalate | 2005577          |
      | ifco6410          | 2001343          |
    And update M_Product:
      | Identifier | IsActive |
      | ifco6410   | Y        |

  Scenario: Per-shipment DESADV export carries the shipment DocumentNo in ShipmentDocumentNo and shipment_documentno

    # Test Kunde 1
    Given the following c_bpartner is changed
      | C_BPartner_ID.Identifier | OPT.IsEdiDesadvRecipient | OPT.EdiDesadvRecipientGLN | OPT.DeliveryRule |
      | 2156425                  | true                     | 1234567890123             | F                |

    And update C_BPartner_Location:
      | C_BPartner_Location_ID.Identifier | OPT.GLN       |
      | 2205175                           | 1234567890123 |

    And load EXP_Processor_Type
      | EXP_Processor_Type_ID.Identifier | Value    |
      | rabbitMQType                     | RabbitMQ |

    And metasfresh contains Exp_Processor
      | EXP_Processor_ID.Identifier | Name      | EXP_Processor_Type_ID.Identifier |
      | expProcessor                | ediExport | rabbitMQType                     |

    And metasfresh contains AD_Replication_Strategy
      | AD_ReplicationStrategy_ID.Identifier | Name     | EntityType | EXP_Processor_ID.Identifier |
      | replicationStrategy                  | rabbitMQ | U          | expProcessor                |

    #  metasfresh
    And update AD_Client
      | AD_Client_ID.Identifier | AD_ReplicationStrategy_ID.Identifier |
      | 1000000                 | replicationStrategy                  |

    And update EXP_ProcessorParameter for the following EXP_Processor
      | EXP_Processor_ID.Identifier | Value          | ParameterValue |
      | expProcessor                | exchangeName   | ediExport      |
      | expProcessor                | routingKey     | ediExport      |
      | expProcessor                | isDurableQueue | true           |

    And metasfresh contains C_Orders:
      | Identifier | IsSOTrx | C_BPartner_ID.Identifier | DateOrdered | OPT.POReference |
      | order      | true    | 2156425                  | 2021-04-17  | testReference   |
    And metasfresh contains C_OrderLines:
      | Identifier | C_Order_ID.Identifier | M_Product_ID.Identifier | QtyEntered | OPT.M_HU_PI_Item_Product_ID.Identifier |
      | orderLine  | order                 | convenienceSalate       | 100        | 3010001                                |

    When the order identified by order is completed

    And after not more than 60s, M_ShipmentSchedules are found:
      | Identifier       | C_OrderLine_ID.Identifier | IsToRecompute |
      | shipmentSchedule | orderLine                 | N             |

    And 'generate shipments' process is invoked individually for each M_ShipmentSchedule
      | M_ShipmentSchedule_ID.Identifier | QuantityType | IsCompleteShipments | IsShipToday |
      | shipmentSchedule                 | D            | true                | false       |

    And after not more than 60s, M_InOut is found:
      | M_ShipmentSchedule_ID.Identifier | M_InOut_ID.Identifier |
      | shipmentSchedule                 | shipment              |

    And EDI_Desadv is found:
      | EDI_Desadv_ID.Identifier | C_BPartner_ID.Identifier | C_Order_ID.Identifier |
      | desadv                   | 2156425                  | order                 |

    And EDI_Desadv is enqueued for export
      | EDI_Desadv_ID.Identifier |
      | desadv                   |

    And after not more than 60s, EDI_Desadv records have the following export status
      | EDI_Desadv_ID.Identifier | EDI_ExportStatus |
      | desadv                   | U                |

    And RabbitMQ receives a EDI_Exp_Desadv
      | EDI_Exp_Desadv_ID.Identifier | EXP_Processor_ID.Identifier | EXP_ProcessorParameter.Value |
      | ediExpDesadv                 | expProcessor                | routingKey                   |

    # The per-shipment DESADV must carry the shipment's own delivery-note number (M_InOut.DocumentNo)
    # in both the ShipmentDocumentNo and the shipment_documentno element.
    And EDI_Exp_Desadv export is validated to contain the following element values
      | EDI_Exp_Desadv_ID | TagName             | M_InOut_ID |
      | ediExpDesadv      | ShipmentDocumentNo  | shipment   |
      | ediExpDesadv      | shipment_documentno | shipment   |

    #  Test Kunde 1
    And the following c_bpartner is changed
      | C_BPartner_ID.Identifier | OPT.IsEdiDesadvRecipient | OPT.EdiDesadvRecipientGLN | OPT.DeliveryRule |
      | 2156425                  | false                    | null                      | null             |

    # Reset the location GLN so sibling features on this executor that use location 2205175 don't see a leaked GLN.
    And update C_BPartner_Location:
      | C_BPartner_Location_ID.Identifier | OPT.GLN |
      | 2205175                           | null    |

    # Restore aggregated DESADV mode so sibling DESADV features on this executor start from the default.
    And metasfresh is configured for One-DESADV-Per-Shipment
