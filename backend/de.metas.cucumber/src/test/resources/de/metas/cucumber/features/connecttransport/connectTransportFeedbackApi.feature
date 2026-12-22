@from:cucumber
@allure.label.epic:E0360_Transport_Extralogistik
@allure.label.feature:F29093_Tour
@ghActions:run_on_executor5
Feature: Connect-Transport feedback endpoints are kept out of the API audit
  ## The feedback files of the carrier are posted to /api/v2/connecttransport/... . Their content (mostly foreign files, driver data, PDFs)
  ## must not end up in API_Request_Audit, and the answers must not be wrapped, whatever catch-all audit config an instance has.

  Background:
    Given infrastructure and metasfresh are running
    And the existing user with login 'metasfresh' receives a random a API token for the existing role with name 'WebUI'
    # a catch-all like the one of an instance that audits everything synchronously and wraps every response; its SeqNo is above the one of the shipped Connect-Transport config
    And the API_Audit_Config records with SeqNo 9970 are deactivated
    And the following API_Audit_Config records are created:
      | Identifier | SeqNo | IsForceProcessedAsync | IsSynchronousAuditLoggingEnabled | IsWrapApiResponse |
      | catchAll   | 9970  | N                     | Y                                | Y                 |

  @Id:S34380_TC58
  Scenario: The content of a file posted for a verdict is not stored by the API audit, and the answers of the feedback endpoints carry no audit request id
  _Given an audit config that audits every request and wraps every response
  _When a file with a unique name is posted to the file verdict endpoint, and the fetch config is read
  _Then no stored API request contains the name, and the answers carry no audit request id (the REST helper unwraps wrapped answers, so the id is what shows the audit or the wrapping)
    Given the newest API_Request_Audit record is remembered
    When the metasfresh REST-API endpoint path 'api/v2/connecttransport/fileVerdict' receives a 'POST' request with the payload
      """
      {"folder":"CSV","name":"marker-s34380-tc58.csv","content":"Zm9yZWlnbg=="}
      """
    Then the metasfresh REST-API responds with
      """
      {"verdict":"FOREIGN"}
      """
    And the last REST-API response carries no API_Request_Audit_ID
    And no API_Request_Audit record stores the text 'marker-s34380-tc58'
    When a 'GET' request is sent to metasfresh REST-API 'api/v2/connecttransport/fetchConfig' and fulfills with '200' status code
    Then the metasfresh REST-API responds with
      """
      {"fetchFrom":null}
      """
    And the last REST-API response carries no API_Request_Audit_ID
    And the API_Audit_Config records with SeqNo 9970 are deactivated
