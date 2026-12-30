package net.wooga.jenkins.pipeline.stages

import net.wooga.jenkins.pipeline.config.PipelineConfig
import spock.lang.Specification

class StagesSpec extends Specification {

    PipelineConfig config = Mock(PipelineConfig)

    def "standard initializes empty setup, check, and publish stages"() {
        when:
        def stages = Stages.standard([:], config)

        then:
        stages.setup.when == null
        stages.setup.action == null
        stages.check.when == null
        stages.check.action == null
        stages.publish.when == null
        stages.publish.action == null
    }

    def "configures setup stage via stages.setup closure"() {
        given:
        def ran = false

        when:
        def stages = Stages.fromClosure([RELEASE_TYPE: "snapshot"], config) { s ->
            s.setup = { stage, params, cfg ->
                stage.when = { params.RELEASE_TYPE == "snapshot" }
                stage.action = { ran = true }
            }
        }
        stages.setup.runActionOrElse {}

        then:
        stages.setup.runWhenOrElse { false }
        ran
    }
}
