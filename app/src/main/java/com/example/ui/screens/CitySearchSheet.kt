package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CitySearchResult
import com.example.ui.theme.LocalClimaTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CitySearchSheet(
  query: String,
  results: List<CitySearchResult>,
  isSearching: Boolean,
  onQueryChange: (String) -> Unit,
  onSelectCity: (CitySearchResult) -> Unit,
  onUseMyLocation: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = LocalClimaTokens.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = tokens.opaqueCardBg,
    contentColor = tokens.onCardPrimary,
    shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Buscar ciudad",
        style = MaterialTheme.typography.headlineMedium,
        color = tokens.onCardPrimary,
      )

      OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        placeholder = { Text("Ej. Guadalajara, Monterrey, CDMX") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
              Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
            }
          }
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("city_search_input"),
      )

      FilledTonalButton(
        onClick = onUseMyLocation,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("use_my_location_button"),
      ) {
        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Usar mi ubicación")
      }

      if (isSearching) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
          horizontalArrangement = Arrangement.Center,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(26.dp))
        }
      }

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 300.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(results, key = { "${it.name}_${it.latitude}_${it.longitude}" }) { city ->
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = tokens.opaqueCardElevatedBg,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onSelectCity(city) },
          ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
              Text(
                text = city.name,
                style = MaterialTheme.typography.titleMedium,
                color = tokens.onCardPrimary,
              )
              if (city.subtitle.isNotBlank()) {
                Text(
                  text = city.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.onCardSecondary,
                )
              }
            }
          }
        }
      }
    }
  }
}
