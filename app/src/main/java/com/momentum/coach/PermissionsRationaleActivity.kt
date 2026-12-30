package com.momentum.coach

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.momentum.coach.ui.theme.MomentumTheme

/**
 * Required by Android Health Connect to explain why Momentum requests health permissions.
 */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MomentumTheme(useDynamicColor = false) {
                Scaffold { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = "Confidentialité & Health Connect",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Momentum est une application personnelle de coaching sportif conçue pour ton Pixel 10.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "Les données lues depuis Health Connect (poids de ta balance connectée, pas, fréquence cardiaque, calories brûlées, sommeil et séances Pixel Watch / Fitbit) servent uniquement à :",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "• Suivre l'évolution réelle de ton poids vers tes paliers 2027\n" +
                                "• Ajuster l'intensité de tes plans d'entraînement avec Gemini selon ta récupération\n" +
                                "• Calculer des repères de déficit calorique cohérents avec ta dépense quotidienne\n" +
                                "• Enregistrer tes séances guidées sans doublon",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Tes données restent strictement privées (stockage local + ton propre projet Firebase Firestore) et ne sont jamais vendues ni partagées avec des tiers publicitaires.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            onClick = { finish() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Text("Fermer")
                        }
                    }
                }
            }
        }
    }
}
