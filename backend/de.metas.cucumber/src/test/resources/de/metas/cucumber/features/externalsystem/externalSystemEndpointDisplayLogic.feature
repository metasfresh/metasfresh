@from:cucumber
@allure.label.epic:E0292_EDI
@allure.label.feature:F00380_ExternalSystem_Scripted-Import-Processor
@ghActions:run_on_executor5
Feature: the endpoint interceptor's rules are the dictionary's own
## F00380: ExternalSystem Scripted-Import-Processor
  The interceptor that resets the endpoint fields a new transport or authentication configuration hides
  carries two verbatim copies of the dictionary per field: that field's AD_Field.DisplayLogic, which says
  when the window shows it, and that column's AD_Column.DefaultValue, which is what hiding it leaves
  behind. A copy cannot see the dictionary: a migration script may change a condition, change a default,
  or deactivate a field, and leave the copy behind saying something the dictionary no longer says.
  As a developer changing either side
  I want the build to hold the copies against the live dictionary
  So that a stale copy fails here instead of resetting -- or keeping -- an endpoint field in production

  Background:
    Given infrastructure and metasfresh are running

  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00380_ExternalSystem_Scripted-Import-Processor
  Scenario: every rule repeats its field's condition, and every conditionally shown field has a rule
    Then the ExternalSystem_Endpoint interceptor's display logic is exactly the window's

  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00380_ExternalSystem_Scripted-Import-Processor
  Scenario: every rule repeats its column's default value, and the same columns carry one on both sides
    Then the ExternalSystem_Endpoint interceptor's column defaults are exactly the dictionary's

  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00380_ExternalSystem_Scripted-Import-Processor
  Scenario: the settings of a FormToken upload are offered for FormToken only, the content type for every HTTP endpoint
    Then the ExternalSystem_Endpoint window shows these columns
      | ColumnName              | DisplayLogic                                        | MandatoryLogic                                      |
      | HttpFilenamePattern     | @TransportType/X@='HTTP' & @AuthType/X@='FormToken' |                                                     |
      | HttpCharset             | @TransportType/X@='HTTP' & @AuthType/X@='FormToken' |                                                     |
      | FormTokenReadTimeoutSec | @TransportType/X@='HTTP' & @AuthType/X@='FormToken' |                                                     |
      | ContentType             | @TransportType/X@='HTTP'                            | @TransportType/X@='HTTP' & @AuthType/X@!'FormToken' |

  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00380_ExternalSystem_Scripted-Import-Processor
  Scenario: an upload charset this system cannot write in is refused when the endpoint is saved, a known one is saved
    Then a FormToken ExternalSystem_Endpoint with HttpCharset "no-such-charset" is refused on save with
      | AD_Language | Message                                                                                                                                                                |
      | de_DE       | Upload-Zeichensatz "no-such-charset" ist kein Zeichensatz, in dem dieses System schreiben kann. Bitte einen gültigen angeben, z.B. UTF-8 oder windows-1252.             |
      | en_US       | Upload charset "no-such-charset" is no charset this system can write in. Please enter a valid one, e.g. UTF-8 or windows-1252.                                        |
      | fr_CH       | Le jeu de caractères de l’envoi « no-such-charset » n’est pas un jeu de caractères dans lequel ce système peut écrire. Veuillez en indiquer un valide, p. ex. UTF-8 ou windows-1252. |
    And a FormToken ExternalSystem_Endpoint with HttpCharset "windows-1252" is saved
    And a saved FormToken ExternalSystem_Endpoint whose HttpCharset is changed to "no-such-charset" is refused on save with
      | AD_Language | Message                                                                                                                         |
      | en_US       | Upload charset "no-such-charset" is no charset this system can write in. Please enter a valid one, e.g. UTF-8 or windows-1252. |

  @from:cucumber
  @allure.label.epic:E0292_EDI
  @allure.label.feature:F00380_ExternalSystem_Scripted-Import-Processor
  Scenario: a new FormToken endpoint is stored without the content type of a request body, a new endpoint of another authentication type with it
    Then a new FormToken ExternalSystem_Endpoint is stored without content type
    # the column has no database default: an endpoint of another authentication type still gets the content type it requires
    And a new Token ExternalSystem_Endpoint without content type is stored with content type "application/json"
