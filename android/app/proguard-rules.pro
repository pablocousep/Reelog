# Reglas de R8 propias de LogEmAll. Las librerías traen las suyas y Android protege solo lo que sale en el manifiesto.
# Cuantas menos, mejor: cada regla de más baja las medidas que mira Google Play.

# Los informes de fallos conservan el número de línea (el nombre real se recupera con mapping.txt)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
