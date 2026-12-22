package me.whereareiam.toolkit.shipshape.api.java

/** One package of a module's source set, as the folder that directly holds its files. */
data class PackageFolder(
	/** The folder by its path from the root project's folder, which is how a breach names a package. */
	val path: String,
	/** The package the folder below its source root stands for. */
	val name: String,
)
