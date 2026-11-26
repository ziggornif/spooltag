package io.github.ziggornif.spooltag.opt.container

fun diffBlocks(old: ByteArray, new: ByteArray, blockSize: Int): List<Int> {
    require(blockSize > 0) { "Block size must be positive" }
    require(old.size == new.size) { "Tag images must have the same size" }
    return buildList {
        for (start in old.indices step blockSize) {
            val end = start + minOf(blockSize, old.size - start)
            if ((start until end).any { old[it] != new[it] }) add(start / blockSize)
        }
    }
}
