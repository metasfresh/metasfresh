@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport replay - rebuild the orders behind a CT upload file and compare the final send with it
  ## Rebuilds depots, customers, products and sales orders from a reference CT upload file, runs the final send of the run day
  ## and compares the stops of the final send with the file, per stop (tour, depot, delivery address, direction).
  ## The allowed differences (separator, empty skills, new order key and ERP references, order numbers, placeholders, e-mail, depot coordinates,
  ## the depot split of one key) are not differences. Pickup rows are skipped by the variant "without pickups".
  ## The carrier's feedback files (spec 1.9 examples) are then put on the replayed run's delivery stops in Z_PLACE_ID order and posted as the poller does.
  ## Run day in all scenarios: Monday 2026-11-23, send start 06:30, cut-off 14:30, final send 14:40.

  Background:
    Given infrastructure and metasfresh are running
    And CT: all leftover Connect-Transport state is cleaned
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    And set sys config boolean value true for sys config de.metas.report.jasper.IsMockReportService
    And metasfresh has date and time 2026-11-23T07:00:00+01:00[Europe/Berlin]
    And the following API_Audit_Config records are created:
      | Identifier  | SeqNo | OPT.Method | OPT.PathPrefix                       | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | wait4result | 9     | POST       | api/v2/externalsystem/externalstatus | N                     | Y                                | N                 |
    And metasfresh contains ExternalSystem_Config with ScriptedExportConversion
      | ExternalSystem_Config_ID | ExternalSystem_Config_ScriptedExportConversion_ID | AD_Process_OutboundData_ID.Value | TableName |
      | ctConfig                 | ctScriptedConfig                                  | CT_Send_OutboundJSON             | CT_Send   |
    And the CT scripted-export config "ctScriptedConfig" is used


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC21
  Scenario: A 5-row file of deliveries is rebuilt, the final send is made and its stops match the file
  _Given a file with 2 deliveries of one address from 2 depots, a Tagtour delivery, an accessory delivery and a price customer with a Kommission text
  _When the final send of the run day is made and its upload is reported OK
  _Then the 5 stops of the final send match the file
    Given CT reference data is created from CT upload file "replay-smoke.csv" for run date "2026-11-23"
    When the CT final send of run date "2026-11-23" is executed and reported uploaded
    Then the CT file of that final send matches CT upload file "replay-smoke.csv" with the allowed differences
      | StopCount |
      | 5         |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC22
  Scenario: The pickup row of a file is skipped when the orders are rebuilt and when the final send is compared
  _Given the same file plus the pickup of one customer, read without pickups
  _When the final send of the run day is made and its upload is reported OK
  _Then the 5 stops of the final send match the file without its pickup row
    Given CT reference data is created from CT upload file "replay-smoke-pickup.csv" for run date "2026-11-23" without pickups
    When the CT final send of run date "2026-11-23" is executed and reported uploaded
    Then the CT file of that final send matches CT upload file "replay-smoke-pickup.csv" with the allowed differences
      | StopCount |
      | 5         |


  # ##########################################################################################################################
  # ##########################################################################################################################

  @Id:S34380_TC69
  Scenario: The carrier's planned tour and a delivered stop with its PDF are applied to the replayed run
  _Given the 5-row file rebuilt, finally sent and its upload reported OK
  _When the carrier's tour_assigned example file is put on the first two delivery stops of the run (Z_PLACE_ID order) and posted
  _Then the run has the carrier's tour with its driver, and the two stops are planned on it with the position NR and their ETAs
  _When the carrier's order_finished example file and its PDF are put on the first delivery stop and posted
  _Then that stop is delivered with its result code and carries the PDF and the delivery note; the second stop stays planned
    Given CT reference data is created from CT upload file "replay-smoke.csv" for run date "2026-11-23"
    And the CT final send of run date "2026-11-23" is executed and reported uploaded

    # the first delivery of the file is the 4th stop of the tour, the second one the 5th
    When CT feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is applied to the stops of run date "2026-11-23"
    And the shipment schedules of the CT feedback file stops are loaded:
      | FileStop                     | M_ShipmentSchedule_ID | Z_PLACE_ID  | A_PLACE_ID |
      | 20261201-N-1000102-D-0-12345 | replaySchedule1       | 10001-54321 | 0-55500    |
      | 20261201-N-1000101-D-0-12345 | replaySchedule2       | 10001-54321 | 0-55600    |
    And CT: the current planning of shipment schedule replaySchedule1 is loaded as replayPlanning1
    And CT: the current planning of shipment schedule replaySchedule2 is loaded as replayPlanning2
    Then CT: the Connect-Transport tours of the run of send "replayFinalN" are, in any order:
      | TourRef              | DriverName | DriverEMail            | IsActive | IsFinished | TourStart |
      | 2026_12_01_Nachttour | driver.one | driver.one@example.com | Y        | N          | null      |
    And CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | TourRef              | CT_StopSeqNo | CT_ETA_Arrived   | CT_ETA_Done      | CT_AssignedReceivedAt | IsCT_FinalSent |
      | replayPlanning1        | P         | 2026_12_01_Nachttour | 4            | 2026-11-23T17:13 | 2026-11-23T17:18 | 2026-11-23T14:40      | Y              |
      | replayPlanning2        | P         | 2026_12_01_Nachttour | 5            | 2026-11-23T17:28 | 2026-11-23T17:33 | 2026-11-23T14:40      | Y              |

    # the result file of the carrier for one stop: code 202 (delivered, signed), with the PDF it names
    When CT feedback file "1797537818022_order_finished_driver.one_example.com_Z_20261217-N-1000104-D-0-12345.csv" is applied to the stops of run date "2026-11-23"
    And the shipment schedules of the CT feedback file stops are loaded:
      | FileStop                     | M_ShipmentSchedule_ID | Z_PLACE_ID  | A_PLACE_ID |
      | 20261217-N-1000104-D-0-12345 | replaySchedule1       | 10001-54321 | 0-55500    |
    And CT: the current planning of shipment schedule replaySchedule1 is loaded as replayPlanning1
    And CT: the current planning of shipment schedule replaySchedule2 is loaded as replayPlanning2
    Then CT: validate the Connect-Transport columns of M_Delivery_Planning:
      | M_Delivery_Planning_ID | CT_Status | CT_ResultCode | CT_ResultAt             | TourRef              | CT_StopSeqNo | IsCT_FinalSent |
      | replayPlanning1        | D         | 202           | 2026-12-17T21:03:38.022 | 2026_12_01_Nachttour | 4            | Y              |
      | replayPlanning2        | P         | 0             | null                    | 2026_12_01_Nachttour | 5            | Y              |
    And CT: the attachments of the delivery planning replayPlanning1 are exactly, in any order:
      | FileName                                  | Document | ContentContains                                |
      | Z_{stop:replaySchedule1}.pdf              | pod      | %PDF-                                          |
      | Zustellhinweis-{stop:replaySchedule1}.txt | note     | Lieferung für das Büro, Unterschrift vorhanden |
    And CT: 0 notifications contain "for stop"
