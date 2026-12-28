@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport replay - rebuild the orders behind a CT upload file and compare the final send with it
  ## Rebuilds depots, customers, products and sales orders from a reference CT upload file, runs the final send of the run day
  ## and compares the stops of the final send with the file, per stop (tour, depot, delivery address, direction).
  ## The allowed differences (separator, empty skills, new order key and ERP references, order numbers, placeholders, e-mail, depot coordinates,
  ## the depot split of one key) are not differences. Pickup rows are skipped by the variant "without pickups"; the variant "with pickups"
  ## rebuilds each of them as a return pickup at the address it is collected from (A_PLACE_ID).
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
  Scenario: The pickup row of a file is rebuilt as a return pickup and goes with the delivery of the lower depot to its address
  _Given the same file plus the pickup of 2 old tyres at customer 10001, whose address gets deliveries from depots 0-55500 and 0-55600
  _When the final send of the run day is made and its upload is reported OK
  _Then the final send has the 5 delivery stops and the pickup stop of the file, the pickup with depot 0-55500 (the lower warehouse id)
    Given CT reference data is created from CT upload file "replay-smoke-pickup.csv" for run date "2026-11-23" with pickups
    When the CT final send of run date "2026-11-23" is executed and reported uploaded
    Then the CT file of that final send matches CT upload file "replay-smoke-pickup.csv" with the allowed differences
      | StopCount |
      | 6         |
