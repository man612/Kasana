package id.lajur.mobile

import kotlin.test.*

class AiConfigurationTest{
    private val feature=AiFeature.Categorization
    private fun pair():AiConfiguration=AiConfiguration().add("Satu",AiProvider.OpenAi,"model-uji")!!
        .add("Dua",AiProvider.Custom,"model-uji-2")!!
    @Test fun privateConnectionsNeverFallbackToServerWhenUnavailable(){
        val c=pair()
        assertIs<AiResolution.AllConnectionsDown>(c.resolve(feature,true))
        val active=c.sampleHealth("sample-ai-2",AiHealth.Valid)!!
        assertEquals("sample-ai-2",assertIs<AiResolution.Default>(active.resolve(feature,true)).profile.id)
        assertIs<AiResolution.AllConnectionsDown>(active.resolve(feature,true,setOf("sample-ai-2")))
        assertIs<AiResolution.ServerDefault>(AiConfiguration().resolve(feature,true))
        assertIs<AiResolution.Unserved>(AiConfiguration().resolve(feature,false))
    }
    @Test fun explicitSelectionRetriesInvalidAndDeletedPinResets(){
        val c=pair().choose(feature,AiPick.Connection("sample-ai-1"))!!
        assertEquals(AiHealth.Invalid,assertIs<AiResolution.Configured>(c.resolve(feature,true)).profile.health)
        assertEquals(AiResolution.ConfiguredServer,c.choose(feature,AiPick.Server,true)!!.resolve(feature,true))
        assertNull(c.choose(feature,AiPick.Server,false))
        val deleted=c.remove("sample-ai-1")!!
        assertFalse(feature in deleted.picks)
        assertIs<AiResolution.AllConnectionsDown>(deleted.resolve(feature,true))
        assertNull(c.choose(feature,AiPick.Connection("missing")))
    }
    @Test fun constraintsAndOrderAreGuarded(){
        val c=pair().sampleHealth("sample-ai-1",AiHealth.Valid)!!.sampleHealth("sample-ai-2",AiHealth.Valid)!!
        assertNull(c.add("satu",AiProvider.Google,"sample"))
        assertNull(c.add("a".repeat(51),AiProvider.Google,"sample"))
        assertNull(c.edit("sample-ai-1","Satu",AiProvider.Google,"x".repeat(201)))
        assertNull(c.duplicate("sample-ai-1","Dua"))
        assertEquals("sample-ai-2",assertIs<AiResolution.Default>(c.makeDefault("sample-ai-2")!!.resolve(feature)).profile.id)
        assertEquals(AiHealth.Invalid,c.edit("sample-ai-1","Satu",AiProvider.Google,"new")!!.profiles.first().health)
        var full=AiConfiguration()
        repeat(20){full=full.add("Sample $it",AiProvider.Custom,"sample")!!}
        assertNull(full.add("Overflow",AiProvider.Custom,"sample"))
    }
    @Test fun customInstructionsNeverApplyToServer(){
        assertNull(AiConfiguration().saveInstructions("Jangan bagikan"))
        val c=pair().sampleHealth("sample-ai-1",AiHealth.Valid)!!.saveInstructions("  Contoh uji  ")!!
        assertEquals("Contoh uji",c.instructionsFor(feature,true))
        assertNull(c.choose(feature,AiPick.Server,true)!!.instructionsFor(feature,true))
        assertNull(c.saveInstructions("x".repeat(2001)))
        assertNull(c.remove("sample-ai-1")!!.instructionsFor(feature,true))
    }
}
