package scripts

import spock.lang.Unroll
import tools.DeclarativeJenkinsSpec

class BuildPrivateGradlePluginSpec extends DeclarativeJenkinsSpec {
    private static final String SCRIPT_PATH = "vars/buildPrivateGradlePlugin.groovy"

    def setup() {
        binding.setVariable("params", [RELEASE_TYPE: "snapshot", RELEASE_SCOPE: "patch"])
        binding.setVariable("BRANCH_NAME", "any")
        credentials.addUsernamePassword('github_access', "usr", "pwd")
        credentials.addUsernamePassword('artifactory_publish', "user", "key")
        credentials.addString('ossrh.signing.key', "signingKey")
        credentials.addString('ossrh.signing.key_id', "keyId")
        credentials.addString('ossrh.signing.passphrase', "passphrase")
    }

    def "skips setup stage when not configured"() {
        given: "loaded buildPrivateGradlePlugin without setup"
        def buildPrivateGradlePlugin = loadSandboxedScript(SCRIPT_PATH) {
            params.RELEASE_TYPE = "rc"
            params.RELEASE_SCOPE = "minor"
        }

        when: "running pipeline with clearWs enabled"
        inSandbox {
            buildPrivateGradlePlugin(platforms: ["macos"], clearWs: true)
        }

        then: "only preparation and publish clean their workspaces"
        calls["cleanWs"].length == 2
    }

    @Unroll("runs setup closure before check and publish on #releaseType release")
    def "runs setup closure before check and publish"() {
        given: "loaded buildPrivateGradlePlugin"
        def buildPrivateGradlePlugin = loadSandboxedScript(SCRIPT_PATH) {
            params.RELEASE_TYPE = releaseType
            params.RELEASE_SCOPE = releaseScope
            env.JAVA_17_HOME = "java_17_home"
        }
        def setupJavaHome = null
        def setupReleaseType = null

        when: "running pipeline with setup closure"
        inSandbox {
            buildPrivateGradlePlugin(
                    platforms: ["macos"],
                    javaVersion: 17,
                    clearWs: true,
                    setup: {
                        setupJavaHome = binding.env.JAVA_HOME
                        setupReleaseType = binding.env.RELEASE_TYPE
                        buildPrivateGradlePlugin.sh(script: "./gradlew publishBinaryPackages")
                    }
            )
        }

        then: "setup ran with configured javaVersion and RELEASE_TYPE"
        setupJavaHome == "java_17_home"
        setupReleaseType == (releaseType ?: "snapshot")

        and: "setup gradle command executed before check and publish"
        def gradleCalls = getShGradleCalls().toList()
        def setupIdx = gradleCalls.findIndexOf { it.contains("publishBinaryPackages") }
        def publishIdx = gradleCalls.findIndexOf { it.contains("-x check") }
        setupIdx == 0
        publishIdx > setupIdx
        if (expectCheck) {
            def checkIdx = gradleCalls.findIndexOf { it.contains(" check") && !it.contains("-x check") }
            checkIdx > setupIdx && checkIdx < publishIdx
        }

        and: "setup cleans its workspace when clearWs is enabled"
        calls["cleanWs"].length == (expectCheck ? 4 : 3)

        where:
        releaseType | releaseScope | expectCheck
        null        | null         | true
        "snapshot"  | "patch"      | true
        "rc"        | "minor"      | false
        "final"     | "major"      | false
    }

    def "supports stages.setup directly via javaLibs"() {
        given: "loaded javaLibs"
        def javaLibs = loadSandboxedScript("vars/javaLibs.groovy") {
            params.RELEASE_TYPE = "rc"
            params.RELEASE_SCOPE = "minor"
        }
        def order = []

        when: "running javaLibs with stages.setup and stages.publish"
        inSandbox {
            javaLibs(platforms: ["macos"]) { stages ->
                stages.setup = { stage, params, config ->
                    stage.action = { order << "setup" }
                }
                stages.publish = { stage, params, config ->
                    stage.action = { order << "publish" }
                }
            }
        }

        then: "setup executes before publish"
        order == ["setup", "publish"]
    }
}
