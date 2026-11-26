package io.github.ziggornif.spooltag.nfc

import java.io.IOException

sealed class TagError(message: String, cause: Throwable? = null) : Exception(message, cause)

// NoOptRecord and EncodedTooLarge propagate unchanged from opt-core.
class UnsupportedTag(val techs: List<String>) :
    TagError("Tag non supporté (${techs.joinToString()})")
class TagNotBlank : TagError("Ce tag contient déjà un enregistrement OpenPrintTag")
class NoAuxRegion : TagError("Ce tag ne possède pas de zone auxiliaire")
class TagNotReusable : TagError("Ce tag ne peut pas être réutilisé")
class PasswordRequired : TagError("Le mot de passe d’écriture est requis")
class WrongPassword(cause: Throwable? = null) : TagError("Mot de passe d’écriture incorrect", cause)
class BlocksLocked(val blocks: Set<Int>) :
    TagError("Blocs verrouillés (${blocks.joinToString()})")
class WriteRejected(cause: Throwable) : TagError("Écriture refusée par le tag", cause)
class IncompleteWrite(targetImage: ByteArray, cause: Throwable? = null) :
    TagError("Écriture incomplète, repose le téléphone sur le tag", cause) {
    val targetImage: ByteArray = targetImage.copyOf()
}

class TagCommandError(val code: Int) : IOException("Erreur NFC-V 0x${code.toString(16).padStart(2, '0')}")
class InvalidTagResponse : IOException("Réponse NFC-V invalide")
class TagConnectionLost(cause: Throwable? = null) : IOException("Connexion au tag interrompue", cause)
