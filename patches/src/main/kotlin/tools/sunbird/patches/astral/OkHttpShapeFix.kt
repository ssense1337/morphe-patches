package tools.sunbird.patches.astral

import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.matchAllMethodIndicesForEach
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction3rc
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val RESPONSE = "Lm90/n0;"
private const val BUILDER = "Lm90/m0;"
private const val HEADERS_BUILDER = "Lio/sentry/h6;"
private const val STRING = "Ljava/lang/String;"

// Astral 0.14.0 reflects into the response after consuming its body. Give those lookups
// the shape they expect without replacing the host's header handling.
internal val okHttpShapeFix = patch {
    execute {
        val response = mutableClassDefBy(RESPONSE)
        val builder = mutableClassDefBy(BUILDER)
        val headers = mutableClassDefBy(HEADERS_BUILDER)
        if (builder.fields.none { it.name == "f" && it.type == HEADERS_BUILDER }) {
            throw PatchException("Discord's OkHttp response builder no longer stores headers in f")
        }
        headers.requireMethod("h", listOf(STRING), "V")

        // Astral looks up i() by name and parameters. In 359.11, i() is isSuccessful
        // and j() is newBuilder. Keep both host methods and update all their callers.
        response.changeMethod("i", emptyList(), "Z", newName = "astral_is_successful")
        response.changeMethod("j", emptyList(), BUILDER, newName = "i")

        // h(String):void is removeAll. c(String):void parses and adds a raw header line,
        // but would also match Astral's reflective removal lookup. Have c return its
        // input instead; the original void callers already ignore the return value.
        headers.changeMethod("c", listOf(STRING), "V", newReturnType = STRING)
    }
}

private fun MutableClass.requireMethod(name: String, parameters: List<String>, returnType: String) =
    methods.singleOrNull {
        it.name == name && it.returnType == returnType && it.parameterTypes == parameters
    } ?: throw PatchException("Missing OkHttp method $type->$name(${parameters.joinToString("")})$returnType")

private fun MutableClass.changeMethod(
    name: String,
    parameters: List<String>,
    returnType: String,
    newName: String = name,
    newReturnType: String = returnType,
) {
    val target = requireMethod(name, parameters, returnType)
    val replacement = ImmutableMethodReference(type, newName, parameters, newReturnType)
    methodCall(definingClass = type, name = name, parameters = parameters, returnType = returnType)
        .matchAllMethodIndicesForEach(requireMatches = false) { index ->
            val updated = when (val insn = getInstruction<Instruction>(index)) {
                is Instruction35c -> BuilderInstruction35c(
                    insn.opcode, insn.registerCount, insn.registerC, insn.registerD,
                    insn.registerE, insn.registerF, insn.registerG, replacement,
                )
                is Instruction3rc -> BuilderInstruction3rc(
                    insn.opcode, insn.startRegister, insn.registerCount, replacement,
                )
                else -> throw PatchException("Unsupported OkHttp call to $replacement: ${insn.opcode}")
            }
            replaceInstruction(index, updated)
        }

    if (returnType != newReturnType) {
        val implementation = target.implementation ?: throw PatchException("Missing body for $target")
        val input = implementation.registerCount - 1
        implementation.instructions.indices.forEach { index ->
            if (implementation.instructions[index].opcode == Opcode.RETURN_VOID) {
                target.replaceInstruction(index, BuilderInstruction11x(Opcode.RETURN_OBJECT, input))
            }
        }
    }

    // The signature participates in the method sets' hash keys.
    val virtuals = virtualMethods
    virtuals.remove(target)
    methods.remove(target)
    target.name = newName
    target.returnType = newReturnType
    methods.add(target)
    virtuals.add(target)
}
