<%@ page contentType="text/html; charset=iso-8859-1" language="java"
	import="java.util.Locale, java.util.Properties, java.util.ResourceBundle, java.sql.*,java.io.*,java.net.*,org.owasp.encoder.Encode, dbProcs.*, utils.*"
	errorPage=""%>

<%
	ShepherdLogManager.logEvent(request.getRemoteAddr(), request.getHeader("X-Forwarded-For"), "DEBUG: aboutShepherd.jsp *************************");

/**
 * This file is part of the Security Shepherd Project.
 * 
 * The Security Shepherd project is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.<br/>
 * 
 * The Security Shepherd project is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.<br/>
 * 
 * You should have received a copy of the GNU General Public License
 * along with the Security Shepherd project.  If not, see <http://www.gnu.org/licenses/>. 
 * 
 * @author Mark Denihan
 */
 
if (request.getSession() != null)
{
HttpSession ses = request.getSession();
Getter get = new Getter();
//Getting CSRF Token from client
Cookie tokenCookie = null;
try
{
	tokenCookie = Validate.getToken(request.getCookies());
}
catch(Exception htmlE)
{
	ShepherdLogManager.logEvent(request.getRemoteAddr(), request.getHeader("X-Forwarded-For"), "DEBUG(enableFeedback.jsp): tokenCookie Error:" + htmlE.toString());
}
// validateAdminSession ensures a valid session, and valid administrator credentials
// Also, if tokenCookie != null, then the page is good to continue loading
// Token is now validated when accessing admin pages to stop attackers causing other users to tigger logs of access attempts
Object tokenParmeter = request.getParameter("csrfToken");
if(Validate.validateAdminSession(ses, tokenCookie, tokenParmeter))
{
	//Logging Username
	ShepherdLogManager.logEvent(request.getRemoteAddr(), request.getHeader("X-Forwarded-For"), "Accessed by: " + ses.getAttribute("userName").toString(), ses.getAttribute("userName"));
// Getting Session Variables
//The org.owasp.encoder.Encode class should be used to encode any softcoded data. This should be performed everywhere for safety

String csrfToken = Encode.forHtml(tokenCookie.getValue());
String ApplicationRoot = getServletContext().getRealPath("");
// Maven writes the pom.xml version into the WAR
Properties build = new Properties();
try (InputStream in = getServletContext().getResourceAsStream("/META-INF/maven/owaspSecurityShepherd/owaspSecurityShepherd/pom.properties"))
{
	if(in != null)
		build.load(in);
}
String version = Encode.forHtml(build.getProperty("version", "unknown"));
%>
<h1 class="title">The OWASP Security Shepherd Project</h1>
<p>
	You are currently using Security Shepherd version <%= version %><br>
	<br> The OWASP Security Shepherd project is a web and mobile
	application security training platform. Security Shepherd has been
	designed to foster and improve security awareness among a varied
	skill-set demographic. The aim of this project is to take AppSec
	novices or experienced engineers and sharpen their penetration testing
	skill set to security expert status. For more information, please visit
	the <a href="http://bit.ly/owaspSecurityShepherd">OWASP Security
		Shepherd Wiki Page</a>. <br>
	<br> Please report any bugs or any feature requests on the <a
		href="http://bit.ly/securityShepherdGithub">OWASP Security
		Shepherd Git Repository</a>.
</p>
<%= Analytics.sponsorshipMessage(new Locale(Validate.validateLanguage(request.getSession()))) %>
<br />
<br />
<div id="badData" style="display: none;"></div>
<% if(Analytics.googleAnalyticsOn) { %><%= Analytics.googleAnalyticsScript %>
<% } %>
<%
}
else
{
response.sendRedirect("../../loggedOutSheep.html");
}
}
else
{
response.sendRedirect("../../loggedOutSheep.html");
}
%>
