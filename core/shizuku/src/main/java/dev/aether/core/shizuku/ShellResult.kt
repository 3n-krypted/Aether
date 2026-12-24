package dev.aether.core.shizuku

import android.os.Parcel
import android.os.Parcelable
import androidx.annotation.Keep

@Keep
data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) : Parcelable {

    val isSuccess: Boolean get() = exitCode == 0

    constructor(parcel: Parcel) : this(
        exitCode = parcel.readInt(),
        stdout = parcel.readString().orEmpty(),
        stderr = parcel.readString().orEmpty()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(exitCode)
        parcel.writeString(stdout)
        parcel.writeString(stderr)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<ShellResult> {
        override fun createFromParcel(parcel: Parcel): ShellResult = ShellResult(parcel)
        override fun newArray(size: Int): Array<ShellResult?> = arrayOfNulls(size)
    }
}
