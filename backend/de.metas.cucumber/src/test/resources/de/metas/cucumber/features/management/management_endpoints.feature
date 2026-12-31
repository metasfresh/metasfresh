@from:cucumber
@allure.label.epic:E0205_System_Monitoring
@allure.label.feature:F40020_Management_Endpoints
@ghActions:run_on_executor10
Feature: Management endpoints of the app server

  The app server serves its management endpoints at the root path.
  `health` and `info` are open for everyone: the container health check and the rollout check read them.
  Every other management endpoint is switched off by default and answers like any unknown path.
  If one is switched on, it needs the management token that is configured for the app server.
  For these scenarios, `metrics` and `loggers` are switched on when the app server is started.

  Background:
    Given infrastructure and metasfresh are running


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  Scenario: 'info' is served
    When a 'GET' request without authentication is sent to metasfresh REST-API 'info' expecting status '200'


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  Scenario: 'health' is served
  It answers 503 instead of 200 while a monitored backing service is not reachable, e.g. in a test environment without search service.
    When a 'GET' request without authentication is sent to metasfresh REST-API 'health' expecting one of the statuses '200,503'


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  Scenario Outline: '<path>' without a token is rejected
    When a 'GET' request without authentication is sent to metasfresh REST-API '<path>' expecting status '401'

    Examples:
      | path         |
      | metrics      |
      | loggers      |
      | loggers/ROOT |


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  Scenario Outline: '<path>' with the management token is served
    Given the management token is used for the REST-API requests
    When a 'GET' request is sent to metasfresh REST-API '<path>' and fulfills with '200' status code

    Examples:
      | path         |
      | metrics      |
      | loggers/ROOT |


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  Scenario Outline: '<path>' with a user's API token of the role '<role>' is rejected
    Given the existing user with login 'metasfresh' receives a random a API token for the existing role with name '<role>'
    When a 'GET' request is sent to metasfresh REST-API '<path>' and fulfills with '401' status code

    Examples:
      | path         | role  |
      | metrics      | WebUI |
      | loggers/ROOT | WebUI |
      | metrics      | Admin |


# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
# ######################################################################################################################
  Scenario Outline: '<path>' is switched off by default, so it is not available, even with the management token
    Given the management token is used for the REST-API requests
    When a 'GET' request without authentication is sent to metasfresh REST-API '<path>' expecting status '404'
    And a 'GET' request is sent to metasfresh REST-API '<path>' and fulfills with '404' status code

    Examples:
      | path       |
      | prometheus |
      | threaddump |
      | env        |
      | jolokia    |
