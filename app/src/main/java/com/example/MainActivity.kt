package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FunkinChartScreen
import com.example.ui.theme.FunkinChartTheme
import com.example.viewmodel.ChartEditorViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FunkinChartTheme {
        val editorViewModel: ChartEditorViewModel = viewModel()
        FunkinChartScreen(viewModel = editorViewModel)
      }
    }
  }
}
