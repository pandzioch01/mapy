package com.example.mapa;

import androidx.appcompat.app.AppCompatActivity;

public class MyWeather extends AppCompatActivity {
    String CITY = "Gdansk,pl";
    String MY_API = "";
    protected String doInBackground(String... args){
        String response = HttpRequest.executeGet(
                "" + CITY + "" + MY_API
        );
        return response;
    }
}
