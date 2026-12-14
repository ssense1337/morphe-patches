package tools.sunbird.patches.astral

import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction21c
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction31c
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction31c
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.rewriter.DexRewriter
import com.android.tools.smali.dexlib2.rewriter.Rewriter
import com.android.tools.smali.dexlib2.rewriter.RewriterModule
import com.android.tools.smali.dexlib2.rewriter.Rewriters
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore
import com.android.tools.smali.dexlib2.writer.pool.DexPool

internal fun retargetLoaderDex(data: ByteArray, target: String): ByteArray {
    val dex = DexBackedDexFile.fromInputStream(Opcodes.getDefault(), data.inputStream().buffered())
    val replacement = ImmutableStringReference(target)
    var replacements = 0
    val rewriter = DexRewriter(object : RewriterModule() {
        override fun getInstructionRewriter(rewriters: Rewriters): Rewriter<Instruction> = Rewriter { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference as? StringReference
            if (reference?.string != ORIGINAL_PACKAGE) return@Rewriter instruction

            replacements++
            when (instruction) {
                is Instruction21c -> ImmutableInstruction21c(instruction.opcode, instruction.registerA, replacement)
                is Instruction31c -> ImmutableInstruction31c(instruction.opcode, instruction.registerA, replacement)
                else -> throw PatchException("Unsupported Astral package string instruction: ${instruction.opcode}")
            }
        }
    })
    val rewritten = rewriter.dexFileRewriter.rewrite(dex)
    val pool = DexPool(dex.opcodes)
    rewritten.classes.forEach(pool::internClass)
    if (replacements == 0) throw PatchException("Astral loader has no $ORIGINAL_PACKAGE package literal.")
    val output = MemoryDataStore(data.size)
    pool.writeTo(output)
    return output.data
}
